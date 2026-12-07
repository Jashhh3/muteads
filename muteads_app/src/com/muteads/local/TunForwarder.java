package com.muteads.local;

import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.system.OsConstants;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure-Java userspace IPv4 + IPv6 UDP and TCP relay for Android VpnService TUN.
 * Attributes connections per app UID and filters ad hosts by TLS SNI and HTTP Host.
 */
public final class TunForwarder {
    private static final String TAG = "MuteAdsTUN";
    private static final int MTU = 1500;
    private static final int MAX_TCP_PAYLOAD = 1340;
    private static final int MAX_CLIENT_HELLO_BUF = 8192;

    private static final int PROTO_TCP = 6;
    private static final int PROTO_UDP = 17;

    private static final int FLAG_FIN = 0x01;
    private static final int FLAG_SYN = 0x02;
    private static final int FLAG_RST = 0x04;
    private static final int FLAG_PSH = 0x08;
    private static final int FLAG_ACK = 0x10;

    private final VpnService vpn;
    private final ParcelFileDescriptor pfd;
    private final FileInputStream tunIn;
    private final FileOutputStream tunOut;
    private final ConnectivityManager cm;
    private final PackageManager pm;
    private final Set<String> protectedSnapshot;
    private final Object writeLock = new Object();
    private final ExecutorService executor = createBoundedPool();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Map<String, TcpSession> tcpSessions = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private volatile List<String> patterns;
    private volatile Set<String> allowSet;

    private static ExecutorService createBoundedPool() {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
            2, 24, 20L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(128),
            new ThreadPoolExecutor.DiscardOldestPolicy()
        );
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    public TunForwarder(
            VpnService vpn,
            ParcelFileDescriptor pfd,
            List<String> patterns,
            Set<String> allowSet,
            ConnectivityManager cm,
            PackageManager pm,
            Set<String> protectedSnapshot) {
        this.vpn = vpn;
        this.pfd = pfd;
        this.patterns = patterns;
        this.allowSet = allowSet;
        this.cm = cm;
        this.pm = pm;
        this.protectedSnapshot = protectedSnapshot;
        this.tunIn = new FileInputStream(pfd.getFileDescriptor());
        this.tunOut = new FileOutputStream(pfd.getFileDescriptor());
    }

    public void updateRules(List<String> patterns, Set<String> allowSet) {
        this.patterns = patterns;
        this.allowSet = allowSet;
    }

    public void start() {
        executor.submit(this::readLoop);
    }

    public void stop() {
        running.set(false);
        for (TcpSession s : tcpSessions.values()) {
            s.close(false);
        }
        tcpSessions.clear();
        executor.shutdownNow();
    }

    private String resolveOwnerPkg(byte[] srcIp, int srcPort, byte[] dstIp, int dstPort) {
        if (protectedSnapshot != null && protectedSnapshot.size() == 1) {
            return protectedSnapshot.iterator().next();
        }
        if (cm != null && pm != null) {
            try {
                InetSocketAddress local = new InetSocketAddress(InetAddress.getByAddress(srcIp), srcPort);
                InetSocketAddress remote = new InetSocketAddress(InetAddress.getByAddress(dstIp), dstPort);
                int uid = cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, local, remote);
                if (uid > 0) {
                    String[] pkgs = pm.getPackagesForUid(uid);
                    if (pkgs != null && pkgs.length > 0) {
                        if (protectedSnapshot != null) {
                            for (String p : pkgs) {
                                if (protectedSnapshot.contains(p)) return p;
                            }
                        }
                        return pkgs[0];
                    }
                }
            } catch (Throwable ignored) {}
        }
        return (protectedSnapshot != null && !protectedSnapshot.isEmpty())
            ? protectedSnapshot.iterator().next()
            : "protected.app";
    }

    private void readLoop() {
        byte[] buf = new byte[MTU + 128];
        while (running.get()) {
            try {
                int len = tunIn.read(buf);
                if (len <= 0) continue;
                int version = (buf[0] >> 4) & 0xF;
                if (version == 4) {
                    if (len < 20) continue;
                    int ihl = (buf[0] & 0xF) * 4;
                    if (ihl < 20 || len < ihl) continue;
                    int totalLen = Math.min(len, u16(buf, 2));
                    if (totalLen < ihl) continue;
                    int proto = buf[9] & 0xFF;
                    byte[] pkt = Arrays.copyOf(buf, totalLen);
                    byte[] srcIp = Arrays.copyOfRange(pkt, 12, 16);
                    byte[] dstIp = Arrays.copyOfRange(pkt, 16, 20);
                    dispatchTransport(pkt, proto, ihl, totalLen, srcIp, dstIp);
                } else if (version == 6) {
                    if (len < 40) continue;
                    int payloadLen = u16(buf, 4);
                    int totalLen = Math.min(len, 40 + payloadLen);
                    if (totalLen < 40) continue;
                    int nextHdr = buf[6] & 0xFF;
                    byte[] pkt = Arrays.copyOf(buf, totalLen);
                    byte[] srcIp = Arrays.copyOfRange(pkt, 8, 24);
                    byte[] dstIp = Arrays.copyOfRange(pkt, 24, 40);
                    dispatchTransport(pkt, nextHdr, 40, totalLen, srcIp, dstIp);
                }
            } catch (IOException e) {
                if (running.get()) {
                    Log.w(TAG, "TUN read stopped: " + e.getMessage());
                }
                break;
            }
        }
    }

    private void dispatchTransport(byte[] pkt, int proto, int off, int totalLen, byte[] srcIp, byte[] dstIp) {
        if (proto == PROTO_UDP) {
            handleUdp(pkt, off, totalLen, srcIp, dstIp);
        } else if (proto == PROTO_TCP) {
            handleTcp(pkt, off, totalLen, srcIp, dstIp);
        }
    }

    private void writePacket(byte[] pkt) {
        if (!running.get()) return;
        synchronized (writeLock) {
            try {
                tunOut.write(pkt);
            } catch (IOException ignored) {
            }
        }
    }

    private void handleUdp(byte[] pkt, int off, int totalLen, byte[] srcIp, byte[] dstIp) {
        if (totalLen < off + 8) return;
        int srcPort = u16(pkt, off);
        int dstPort = u16(pkt, off + 2);
        if (dstPort < 1 || dstPort > 65535) return;
        int udpLen = u16(pkt, off + 4);
        int payloadOff = off + 8;
        int payloadLen = Math.min(udpLen - 8, totalLen - payloadOff);
        if (payloadLen <= 0 || payloadLen > MTU) return;

        final byte[] payload = Arrays.copyOfRange(pkt, payloadOff, payloadOff + payloadLen);

        executor.submit(() -> {
            DatagramSocket ds = null;
            try {
                InetAddress dstAddr = InetAddress.getByAddress(dstIp);
                if (dstAddr.isAnyLocalAddress() || dstAddr.isLoopbackAddress()
                    || dstAddr.isLinkLocalAddress() || dstAddr.isMulticastAddress()) {
                    return;
                }
                ds = new DatagramSocket();
                vpn.protect(ds);
                ds.setSoTimeout(5000);
                ds.send(new DatagramPacket(payload, payload.length, dstAddr, dstPort));

                byte[] rx = new byte[MTU];
                DatagramPacket resp = new DatagramPacket(rx, rx.length);
                ds.receive(resp);
                byte[] replyPayload = Arrays.copyOf(resp.getData(), resp.getLength());
                byte[] replyPkt = buildUdpPacket(dstIp, dstPort, srcIp, srcPort, replyPayload);
                writePacket(replyPkt);
            } catch (Exception ignored) {
            } finally {
                if (ds != null) ds.close();
            }
        });
    }

    private void handleTcp(byte[] pkt, int off, int totalLen, byte[] srcIp, byte[] dstIp) {
        if (totalLen < off + 20) return;
        int srcPort = u16(pkt, off);
        int dstPort = u16(pkt, off + 2);
        long seq = u32(pkt, off + 4);
        long ack = u32(pkt, off + 8);
        int dataOff = ((pkt[off + 12] >> 4) & 0xF) * 4;
        if (dataOff < 20 || off + dataOff > totalLen) return;
        int flags = pkt[off + 13] & 0xFF;
        int payloadOff = off + dataOff;
        int payloadLen = totalLen - payloadOff;

        String key = ipStr(srcIp) + ":" + srcPort + "->" + ipStr(dstIp) + ":" + dstPort;

        if ((flags & FLAG_RST) != 0) {
            TcpSession s = tcpSessions.remove(key);
            if (s != null) s.close(false);
            return;
        }

        if ((flags & FLAG_SYN) != 0 && (flags & FLAG_ACK) == 0) {
            if (dstPort < 1 || dstPort > 65535 || tcpSessions.size() >= 256) return;
            TcpSession existing = tcpSessions.get(key);
            if (existing != null) return;
            String ownerPkg = resolveOwnerPkg(srcIp, srcPort, dstIp, dstPort);
            TcpSession session = new TcpSession(key, ownerPkg, srcIp, srcPort, dstIp, dstPort, (seq + 1) & 0xFFFFFFFFL);
            tcpSessions.put(key, session);
            executor.submit(session::connectAndStart);
            return;
        }

        TcpSession session = tcpSessions.get(key);
        if (session == null) {
            long rstSeq = (flags & FLAG_ACK) != 0 ? ack : 0;
            writePacket(buildTcpPacket(dstIp, dstPort, srcIp, srcPort, rstSeq,
                (seq + Math.max(1, payloadLen)) & 0xFFFFFFFFL, FLAG_RST | FLAG_ACK, null, false));
            return;
        }

        if (payloadLen > 0) {
            byte[] data = Arrays.copyOfRange(pkt, payloadOff, payloadOff + payloadLen);
            session.onClientData(seq, data);
        }
        if ((flags & FLAG_FIN) != 0) {
            session.onClientFin((seq + payloadLen) & 0xFFFFFFFFL);
        }
    }

    private final class TcpSession {
        final String key;
        final String ownerPkg;
        final byte[] clientIp;
        final int clientPort;
        final byte[] remoteIp;
        final int remotePort;
        long clientNextSeq;
        long serverSeq;
        volatile Socket socket;
        volatile OutputStream sockOut;
        volatile boolean closed = false;
        volatile boolean suppressErrLog = false;
        boolean inspected = false;
        ByteArrayOutputStream helloBuf;
        final Object seqLock = new Object();

        TcpSession(String key, String ownerPkg, byte[] clientIp, int clientPort, byte[] remoteIp, int remotePort, long clientNextSeq) {
            this.key = key;
            this.ownerPkg = ownerPkg;
            this.clientIp = clientIp;
            this.clientPort = clientPort;
            this.remoteIp = remoteIp;
            this.remotePort = remotePort;
            this.clientNextSeq = clientNextSeq;
            this.serverSeq = (random.nextInt() & 0x7FFFFFFFL) + 1000;
        }

        void connectAndStart() {
            try {
                InetAddress dstAddr = InetAddress.getByAddress(remoteIp);
                if (dstAddr.isAnyLocalAddress() || dstAddr.isLoopbackAddress()
                    || dstAddr.isLinkLocalAddress() || dstAddr.isMulticastAddress()) {
                    sendRst();
                    close(true);
                    return;
                }
                Socket s = new Socket();
                vpn.protect(s);
                s.connect(new InetSocketAddress(dstAddr, remotePort), 12000);
                s.setSoTimeout(60000);
                this.socket = s;
                this.sockOut = s.getOutputStream();

                long synSeq;
                synchronized (seqLock) {
                    synSeq = serverSeq;
                    serverSeq = (serverSeq + 1) & 0xFFFFFFFFL;
                }
                writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                    synSeq, clientNextSeq, FLAG_SYN | FLAG_ACK, null, true));

                InputStream in = s.getInputStream();
                byte[] buf = new byte[MAX_TCP_PAYLOAD];
                int n;
                while (!closed && running.get() && (n = in.read(buf)) != -1) {
                    if (n > 0) {
                        byte[] chunk = Arrays.copyOf(buf, n);
                        long curSeq;
                        long curAck;
                        synchronized (seqLock) {
                            curSeq = serverSeq;
                            curAck = clientNextSeq;
                            serverSeq = (serverSeq + n) & 0xFFFFFFFFL;
                        }
                        writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                            curSeq, curAck, FLAG_PSH | FLAG_ACK, chunk, false));
                    }
                }
                if (!closed) {
                    sendFin();
                }
            } catch (Exception e) {
                if (!suppressErrLog && !closed) {
                    Log.w(TAG, "TCP err " + key + ": " + e.getMessage());
                }
                if (!closed) {
                    sendRst();
                }
            } finally {
                close(false);
                tcpSessions.remove(key, this);
            }
        }

        void onClientData(long seq, byte[] data) {
            if (closed) return;
            synchronized (seqLock) {
                if (seq != clientNextSeq) {
                    writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                        serverSeq, clientNextSeq, FLAG_ACK, null, false));
                    return;
                }
                clientNextSeq = (clientNextSeq + data.length) & 0xFFFFFFFFL;
                writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                    serverSeq, clientNextSeq, FLAG_ACK, null, false));
            }

            if (!inspected && remotePort == 443) {
                if (helloBuf == null) helloBuf = new ByteArrayOutputStream();
                helloBuf.write(data, 0, data.length);
                byte[] combined = helloBuf.toByteArray();
                if ((combined[0] & 0xFF) == 0x16 && combined.length >= 5) {
                    int expectedLen = 5 + u16(combined, 3);
                    if (combined.length < expectedLen && combined.length < MAX_CLIENT_HELLO_BUF) {
                        return;
                    }
                }
                inspected = true;
                helloBuf = null;
                String sni = extractTlsSni(combined);
                if (sni != null) {
                    if (BlockRules.isBlocked(sni, patterns, allowSet)) {
                        MuteAdsVpnService.recordBlocked(ownerPkg, sni, "TUN_SNI");
                        sendRst();
                        close(true);
                        tcpSessions.remove(key, this);
                        return;
                    } else {
                        MuteAdsVpnService.recordAllowed(ownerPkg, sni, "TUN_SNI");
                    }
                }
                forwardToRemote(combined);
                return;
            }

            if (!inspected && remotePort == 80) {
                inspected = true;
                String host = extractHttpHost(data);
                if (host != null) {
                    if (BlockRules.isBlocked(host, patterns, allowSet)) {
                        MuteAdsVpnService.recordBlocked(ownerPkg, host, "TUN_HTTP");
                        byte[] resp403 = "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII);
                        synchronized (seqLock) {
                            long curSeq = serverSeq;
                            serverSeq = (serverSeq + resp403.length) & 0xFFFFFFFFL;
                            writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                                curSeq, clientNextSeq, FLAG_PSH | FLAG_ACK, resp403, false));
                        }
                        sendFin();
                        close(true);
                        tcpSessions.remove(key, this);
                        return;
                    } else {
                        MuteAdsVpnService.recordAllowed(ownerPkg, host, "TUN_HTTP");
                    }
                }
            }

            forwardToRemote(data);
        }

        private void forwardToRemote(byte[] data) {
            try {
                OutputStream out = sockOut;
                if (out != null) {
                    out.write(data);
                    out.flush();
                }
            } catch (IOException e) {
                if (!closed) {
                    sendRst();
                    close(false);
                    tcpSessions.remove(key, this);
                }
            }
        }

        void onClientFin(long seqBeforeFin) {
            if (closed) return;
            synchronized (seqLock) {
                clientNextSeq = (seqBeforeFin + 1) & 0xFFFFFFFFL;
                writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                    serverSeq, clientNextSeq, FLAG_ACK, null, false));
            }
            if (helloBuf != null && !inspected) {
                byte[] leftover = helloBuf.toByteArray();
                helloBuf = null;
                inspected = true;
                forwardToRemote(leftover);
            }
            try {
                if (socket != null) socket.shutdownOutput();
            } catch (IOException ignored) {}
        }

        void sendFin() {
            synchronized (seqLock) {
                long curSeq = serverSeq;
                serverSeq = (serverSeq + 1) & 0xFFFFFFFFL;
                writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                    curSeq, clientNextSeq, FLAG_FIN | FLAG_ACK, null, false));
            }
        }

        void sendRst() {
            synchronized (seqLock) {
                writePacket(buildTcpPacket(remoteIp, remotePort, clientIp, clientPort,
                    serverSeq, clientNextSeq, FLAG_RST | FLAG_ACK, null, false));
            }
        }

        void close(boolean expected) {
            if (expected) suppressErrLog = true;
            closed = true;
            if (socket != null) {
                try { socket.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static String extractHttpHost(byte[] d) {
        try {
            String s = new String(d, 0, Math.min(d.length, 2048), StandardCharsets.ISO_8859_1);
            for (String line : s.split("\r\n")) {
                if (line.regionMatches(true, 0, "Host:", 0, 5)) {
                    String h = line.substring(5).trim();
                    int colon = h.indexOf(':');
                    return colon > 0 ? h.substring(0, colon) : h;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String extractTlsSni(byte[] d) {
        try {
            if (d.length < 43 || (d[0] & 0xFF) != 0x16 || (d[5] & 0xFF) != 0x01) return null;
            int pos = 43;
            int sidLen = d[pos] & 0xFF;
            pos += 1 + sidLen;
            if (pos + 2 > d.length) return null;
            int csLen = u16(d, pos);
            pos += 2 + csLen;
            if (pos + 1 > d.length) return null;
            int compLen = d[pos] & 0xFF;
            pos += 1 + compLen;
            if (pos + 2 > d.length) return null;
            int extTotal = u16(d, pos);
            pos += 2;
            int end = Math.min(d.length, pos + extTotal);
            while (pos + 4 <= end) {
                int extType = u16(d, pos);
                int extLen = u16(d, pos + 2);
                pos += 4;
                if (pos + extLen > end) break;
                if (extType == 0 && extLen >= 5) {
                    int nameType = d[pos + 2] & 0xFF;
                    int nameLen = u16(d, pos + 3);
                    if (nameType == 0 && pos + 5 + nameLen <= end) {
                        return new String(d, pos + 5, nameLen, StandardCharsets.US_ASCII);
                    }
                }
                pos += extLen;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static byte[] buildUdpPacket(byte[] srcIp, int srcPort, byte[] dstIp, int dstPort, byte[] payload) {
        int ipLen = srcIp.length == 16 ? 40 : 20;
        int udpLen = 8 + payload.length;
        int totalLen = ipLen + udpLen;
        byte[] pkt = new byte[totalLen];
        writeIpHeader(pkt, totalLen, PROTO_UDP, srcIp, dstIp);

        pkt[ipLen] = (byte) (srcPort >> 8);
        pkt[ipLen + 1] = (byte) srcPort;
        pkt[ipLen + 2] = (byte) (dstPort >> 8);
        pkt[ipLen + 3] = (byte) dstPort;
        pkt[ipLen + 4] = (byte) (udpLen >> 8);
        pkt[ipLen + 5] = (byte) udpLen;
        System.arraycopy(payload, 0, pkt, ipLen + 8, payload.length);

        int csum = transportChecksum(srcIp, dstIp, PROTO_UDP, pkt, ipLen, udpLen);
        pkt[ipLen + 6] = (byte) (csum >> 8);
        pkt[ipLen + 7] = (byte) csum;
        return pkt;
    }

    private static byte[] buildTcpPacket(byte[] srcIp, int srcPort, byte[] dstIp, int dstPort,
                                         long seq, long ack, int flags, byte[] payload, boolean includeMss) {
        int ipLen = srcIp.length == 16 ? 40 : 20;
        int optLen = includeMss ? 4 : 0;
        int tcpHdrLen = 20 + optLen;
        int plen = payload == null ? 0 : payload.length;
        int tcpLen = tcpHdrLen + plen;
        int totalLen = ipLen + tcpLen;
        byte[] pkt = new byte[totalLen];
        writeIpHeader(pkt, totalLen, PROTO_TCP, srcIp, dstIp);

        ByteBuffer bb = ByteBuffer.wrap(pkt, ipLen, tcpHdrLen);
        bb.putShort((short) srcPort);
        bb.putShort((short) dstPort);
        bb.putInt((int) seq);
        bb.putInt((int) ack);
        bb.put((byte) ((tcpHdrLen / 4) << 4));
        bb.put((byte) flags);
        bb.putShort((short) 65535);
        bb.putShort((short) 0);
        bb.putShort((short) 0);
        if (includeMss) {
            bb.put((byte) 2);
            bb.put((byte) 4);
            bb.putShort((short) MAX_TCP_PAYLOAD);
        }
        if (plen > 0) {
            System.arraycopy(payload, 0, pkt, ipLen + tcpHdrLen, plen);
        }

        int csum = transportChecksum(srcIp, dstIp, PROTO_TCP, pkt, ipLen, tcpLen);
        pkt[ipLen + 16] = (byte) (csum >> 8);
        pkt[ipLen + 17] = (byte) csum;
        return pkt;
    }

    private static void writeIpHeader(byte[] pkt, int totalLen, int proto, byte[] srcIp, byte[] dstIp) {
        if (srcIp.length == 16) {
            int payloadLen = totalLen - 40;
            pkt[0] = 0x60;
            pkt[4] = (byte) (payloadLen >> 8);
            pkt[5] = (byte) payloadLen;
            pkt[6] = (byte) proto;
            pkt[7] = 64;
            System.arraycopy(srcIp, 0, pkt, 8, 16);
            System.arraycopy(dstIp, 0, pkt, 24, 16);
        } else {
            pkt[0] = 0x45;
            pkt[2] = (byte) (totalLen >> 8);
            pkt[3] = (byte) totalLen;
            pkt[6] = 0x40;
            pkt[8] = 64;
            pkt[9] = (byte) proto;
            System.arraycopy(srcIp, 0, pkt, 12, 4);
            System.arraycopy(dstIp, 0, pkt, 16, 4);
            int csum = checksum(pkt, 0, 20, 0);
            pkt[10] = (byte) (csum >> 8);
            pkt[11] = (byte) csum;
        }
    }

    private static int transportChecksum(byte[] srcIp, byte[] dstIp, int proto, byte[] buf, int off, int len) {
        long sum = 0;
        for (int i = 0; i < srcIp.length; i += 2) {
            sum += ((srcIp[i] & 0xFF) << 8) | (srcIp[i + 1] & 0xFF);
        }
        for (int i = 0; i < dstIp.length; i += 2) {
            sum += ((dstIp[i] & 0xFF) << 8) | (dstIp[i + 1] & 0xFF);
        }
        sum += proto;
        sum += len;
        return checksum(buf, off, len, sum);
    }

    private static int checksum(byte[] buf, int off, int len, long initSum) {
        long sum = initSum;
        int i = off;
        int end = off + len;
        while (i + 1 < end) {
            sum += ((buf[i] & 0xFF) << 8) | (buf[i + 1] & 0xFF);
            i += 2;
        }
        if (i < end) {
            sum += (buf[i] & 0xFF) << 8;
        }
        while ((sum >> 16) != 0) {
            sum = (sum & 0xFFFF) + (sum >> 16);
        }
        return (int) (~sum & 0xFFFF);
    }

    private static int u16(byte[] b, int o) {
        return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF);
    }

    private static long u32(byte[] b, int o) {
        return ((b[o] & 0xFFL) << 24) | ((b[o + 1] & 0xFFL) << 16)
             | ((b[o + 2] & 0xFFL) << 8) | (b[o + 3] & 0xFFL);
    }

    private static String ipStr(byte[] ip) {
        try {
            return InetAddress.getByAddress(ip).getHostAddress();
        } catch (Exception e) {
            return "unknown";
        }
    }
}
