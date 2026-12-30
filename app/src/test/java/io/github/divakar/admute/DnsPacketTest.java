package io.github.divakar.admute;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DnsPacketTest {
    @Test
    public void queryNameAndTypeAreDecoded() {
        byte[] packet = query("ads.example.com");
        List<DnsPacket.Question> questions = DnsPacket.questions(packet, packet.length);

        assertEquals(1, questions.size());
        assertEquals("ads.example.com", questions.get(0).name);
        assertEquals(1, questions.get(0).type);
    }

    @Test
    public void responseWithCompressedNameReturnsAddress() {
        byte[] packet = response("cdn.hotstar.com", "1.2.3.4");
        List<String> answers = DnsPacket.answers(packet, packet.length);

        assertEquals(1, answers.size());
        assertEquals("1.2.3.4", answers.get(0));
    }

    @Test
    public void questionEndPointsPastQuestion() {
        byte[] packet = query("ads.example.com");

        assertEquals(packet.length, DnsPacket.questionsEnd(packet, packet.length));
    }

    @Test
    public void shortPacketIsIgnored() {
        assertTrue(DnsPacket.questions(new byte[]{1, 2, 3}, 3).isEmpty());
        assertTrue(DnsPacket.answers(new byte[]{1, 2, 3}, 3).isEmpty());
    }

    private static byte[] query(String name) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeShort(out, 0x1234);
        writeShort(out, 0x0100);
        writeShort(out, 1);
        writeShort(out, 0);
        writeShort(out, 0);
        writeShort(out, 0);
        writeName(out, name);
        writeShort(out, 1);
        writeShort(out, 1);
        return out.toByteArray();
    }

    private static byte[] response(String name, String address) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeShort(out, 0x1234);
        writeShort(out, 0x8180);
        writeShort(out, 1);
        writeShort(out, 1);
        writeShort(out, 0);
        writeShort(out, 0);
        writeName(out, name);
        writeShort(out, 1);
        writeShort(out, 1);
        writeShort(out, 0xC00C);
        writeShort(out, 1);
        writeShort(out, 1);
        writeInt(out, 60);
        writeShort(out, 4);
        for (String part : address.split("\\.")) {
            out.write(Integer.parseInt(part));
        }
        return out.toByteArray();
    }

    private static void writeName(ByteArrayOutputStream out, String name) {
        for (String label : name.split("\\.")) {
            byte[] bytes = label.getBytes(StandardCharsets.US_ASCII);
            out.write(bytes.length);
            out.write(bytes, 0, bytes.length);
        }
        out.write(0);
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }
}
