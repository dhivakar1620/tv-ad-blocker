package io.github.divakar.admute;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

final class TunDnsHandler {
    static final String TAG = "FilterVpn";
    private static final int DNS_PORT = 53;
    private static final int MAX_ANSWERS = 16;
    private static final AtomicInteger QUERIES = new AtomicInteger();
    private static final AtomicInteger BLOCKED_COUNT = new AtomicInteger();
    private static final int RECENT_LIMIT = 2000;
    private static final Deque<Query> RECENT = new ArrayDeque<>();

    private TunDnsHandler() {
    }

    static final class Query {
        final long timeMs;
        final String name;
        final boolean adHint;

        Query(long timeMs, String name, boolean adHint) {
            this.timeMs = timeMs;
            this.name = name;
            this.adHint = adHint;
        }
    }

    static int queryCount() {
        return QUERIES.get();
    }

    static int blockedCount() {
        return BLOCKED_COUNT.get();
    }

    static synchronized Set<String> hostsBetween(long fromMs, long toMs, boolean adHintOnly,
                                                  Set<String> customBlockHosts) {
        Set<String> hosts = new LinkedHashSet<>();
        for (Query query : RECENT) {
            if (query.timeMs < fromMs || query.timeMs > toMs) continue;
            if (query.adHint != adHintOnly || DomainRules.blocked(query.name, customBlockHosts)) continue;
            hosts.add(query.name);
        }
        return hosts;
    }

    private static synchronized void remember(Query query) {
        RECENT.addLast(query);
        while (RECENT.size() > RECENT_LIMIT) RECENT.removeFirst();
    }

    static synchronized void handle(byte[] packet, int length, OutputStream output, boolean blockAds,
                                    Set<String> customBlockHosts) {
        if (packet == null || length < 28 || length > packet.length) return;
        int version = packet[0] >> 4;
        int headerLength = (packet[0] & 0x0F) * 4;
        if (version != 4 || headerLength < 20 || length < headerLength + 8) return;
        if ((readShort(packet, 6) & 0x1FFF) != 0) return;
        int protocol = packet[9] & 0xFF;
        if (protocol != 17) return;
        int sourceAddress = readInt(packet, 12);
        int destinationAddress = readInt(packet, 16);
        int udpOffset = headerLength;
        int sourcePort = readShort(packet, udpOffset);
        int destinationPort = readShort(packet, udpOffset + 2);
        int udpLength = readShort(packet, udpOffset + 4);
        if (destinationPort != DNS_PORT && sourcePort != DNS_PORT) return;
        int dnsOffset = udpOffset + 8;
        int dnsLength = Math.min(udpLength - 8, length - dnsOffset);
        if (dnsLength < 12 || dnsOffset >= length) return;
        byte[] dns = new byte[dnsLength];
        System.arraycopy(packet, dnsOffset, dns, 0, dnsLength);
        String upstream = address(destinationAddress);
        if (destinationPort == DNS_PORT) {
            forwardQuery(dns, upstream, output, packet, headerLength, udpOffset,
                    sourceAddress, destinationAddress, sourcePort, destinationPort, blockAds, customBlockHosts);
        } else {
            logResponse(dns, upstream);
        }
    }

    private static void forwardQuery(byte[] dns, String upstream, OutputStream output,
                                     byte[] original, int headerLength, int udpOffset,
                                     int sourceAddress, int destinationAddress, int sourcePort, int destinationPort,
                                     boolean blockAds, Set<String> customBlockHosts) {
        List<DnsPacket.Question> questions = DnsPacket.questions(dns, dns.length);
        if (questions.isEmpty()) {
            Log.d(TAG, "query upstream=" + upstream + " unparsed length=" + dns.length);
            return;
        }
        for (DnsPacket.Question question : questions) {
            int number = QUERIES.incrementAndGet();
            boolean adHint = DomainRules.looksLikeAd(question.name);
            remember(new Query(System.currentTimeMillis(), question.name, adHint));
            Log.i(TAG, "query " + number + " upstream=" + upstream + " name=" + question.name
                    + " type=" + question.type + " tag=" + (adHint ? "AD?" : ""));
        }
        byte[] payload = resolveWithSystem(dns, questions, blockAds, customBlockHosts);
        if (payload == null) {
            Log.w(TAG, "dns resolve failed upstream=" + upstream);
            return;
        }
        byte[] reply = buildReply(original, headerLength, udpOffset, payload,
                sourceAddress, destinationAddress, sourcePort, destinationPort);
        try {
            output.write(reply);
            logResponse(payload, upstream);
        } catch (IOException e) {
            Log.w(TAG, "dns reply write failed for " + upstream + ": " + e.getMessage());
        }
    }

    private static byte[] resolveWithSystem(byte[] dns, List<DnsPacket.Question> questions, boolean blockAds,
                                            Set<String> customBlockHosts) {
        int questionEnd = DnsPacket.questionsEnd(dns, dns.length);
        if (questionEnd < 12) return null;
        ByteArrayOutputStream extra = new ByteArrayOutputStream();
        extra.write(dns, 12, questionEnd - 12);
        int answers = 0;
        int blocked = 0;
        for (DnsPacket.Question question : questions) {
            if (blockAds && DomainRules.blocked(question.name, customBlockHosts)) {
                Log.i(TAG, "blocked name=" + question.name);
                BLOCKED_COUNT.incrementAndGet();
                blocked++;
                continue;
            }
            if (answers >= MAX_ANSWERS) break;
            InetAddress[] addresses;
            try {
                addresses = InetAddress.getAllByName(question.name);
            } catch (Exception e) {
                Log.w(TAG, "resolve failed name=" + question.name + ": " + e.getMessage());
                continue;
            }
            for (InetAddress address : addresses) {
                if (answers >= MAX_ANSWERS) break;
                byte[] raw = address.getAddress();
                if (question.type == 1 && raw.length == 4) {
                    byte[] record = answer(1, raw);
                    extra.write(record, 0, record.length);
                    answers++;
                } else if (question.type == 28 && raw.length == 16) {
                    byte[] record = answer(28, raw);
                    extra.write(record, 0, record.length);
                    answers++;
                }
            }
        }
        byte[] body = extra.toByteArray();
        byte[] payload = new byte[12 + body.length];
        System.arraycopy(dns, 0, payload, 0, 12);
        int rcode = blocked > 0 && blocked == questions.size() ? 3 : 0;
        int flags = 0x8000 | (readShort(dns, 2) & 0x0100) | 0x0080 | rcode;
        writeShort(payload, 2, flags);
        writeShort(payload, 6, answers);
        writeShort(payload, 8, 0);
        writeShort(payload, 10, 0);
        System.arraycopy(body, 0, payload, 12, body.length);
        return payload;
    }

    private static byte[] answer(int type, byte[] address) {
        byte[] record = new byte[12 + address.length];
        record[0] = (byte) 0xC0;
        record[1] = 0x0C;
        writeShort(record, 2, type);
        writeShort(record, 4, 1);
        writeInt(record, 6, 60);
        writeShort(record, 10, address.length);
        System.arraycopy(address, 0, record, 12, address.length);
        return record;
    }

    private static byte[] buildReply(byte[] original, int headerLength, int udpOffset, byte[] payload,
                                     int sourceAddress, int destinationAddress, int sourcePort, int destinationPort) {
        int total = headerLength + 8 + payload.length;
        byte[] reply = new byte[total];
        System.arraycopy(original, 0, reply, 0, headerLength);
        writeInt(reply, 12, destinationAddress);
        writeInt(reply, 16, sourceAddress);
        writeShort(reply, udpOffset, destinationPort);
        writeShort(reply, udpOffset + 2, sourcePort);
        writeShort(reply, udpOffset + 4, 8 + payload.length);
        writeShort(reply, udpOffset + 6, 0);
        writeShort(reply, 2, total);
        reply[8] = (byte) 64;
        writeShort(reply, 10, 0);
        System.arraycopy(payload, 0, reply, udpOffset + 8, payload.length);
        writeShort(reply, 10, checksum(reply, 0, headerLength));
        return reply;
    }

    private static void logResponse(byte[] dns, String upstream) {
        List<String> answers = DnsPacket.answers(dns, dns.length);
        if (answers.isEmpty()) return;
        if (answers.size() > 8) answers = answers.subList(0, 8);
        Log.i(TAG, "response upstream=" + upstream + " addresses=" + answers);
    }

    private static int checksum(byte[] buf, int offset, int length) {
        long sum = 0;
        for (int i = 0; i < length; i += 2) {
            int value = (buf[offset + i] & 0xFF) << 8;
            if (i + 1 < length) value |= buf[offset + i + 1] & 0xFF;
            sum += value;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return (int) (~sum & 0xFFFF);
    }

    private static int readShort(byte[] buf, int offset) {
        return ((buf[offset] & 0xFF) << 8) | (buf[offset + 1] & 0xFF);
    }

    private static int readInt(byte[] buf, int offset) {
        return ((buf[offset] & 0xFF) << 24) | ((buf[offset + 1] & 0xFF) << 16)
                | ((buf[offset + 2] & 0xFF) << 8) | (buf[offset + 3] & 0xFF);
    }

    private static void writeShort(byte[] buf, int offset, int value) {
        buf[offset] = (byte) (value >> 8);
        buf[offset + 1] = (byte) value;
    }

    private static void writeInt(byte[] buf, int offset, int value) {
        buf[offset] = (byte) (value >>> 24);
        buf[offset + 1] = (byte) (value >>> 16);
        buf[offset + 2] = (byte) (value >>> 8);
        buf[offset + 3] = (byte) value;
    }

    private static String address(int value) {
        return ((value >>> 24) & 0xFF) + "." + ((value >>> 16) & 0xFF) + "."
                + ((value >>> 8) & 0xFF) + "." + (value & 0xFF);
    }
}
