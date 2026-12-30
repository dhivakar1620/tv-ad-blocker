package io.github.divakar.admute;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class DnsPacket {
    private DnsPacket() {
    }

    static final class Question {
        final String name;
        final int type;

        Question(String name, int type) {
            this.name = name;
            this.type = type;
        }
    }

    static List<Question> questions(byte[] buf, int length) {
        if (buf == null || length < 12 || length > buf.length) return Collections.emptyList();
        int count = readShort(buf, 4);
        int offset = 12;
        List<Question> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Name name = name(buf, offset, length);
            if (name == null || name.end + 4 > length) break;
            result.add(new Question(name.value, readShort(buf, name.end)));
            offset = name.end + 4;
        }
        return result;
    }

    static int questionsEnd(byte[] buf, int length) {
        if (buf == null || length < 12 || length > buf.length) return -1;
        int count = readShort(buf, 4);
        int offset = 12;
        for (int i = 0; i < count; i++) {
            Name name = name(buf, offset, length);
            if (name == null || name.end + 4 > length) return -1;
            offset = name.end + 4;
        }
        return offset;
    }

    static List<String> answers(byte[] buf, int length) {
        if (buf == null || length < 12 || length > buf.length) return Collections.emptyList();
        int questionCount = readShort(buf, 4);
        int answerCount = readShort(buf, 6);
        int offset = 12;
        for (int i = 0; i < questionCount; i++) {
            Name name = name(buf, offset, length);
            if (name == null || name.end + 4 > length) return Collections.emptyList();
            offset = name.end + 4;
        }
        List<String> result = new ArrayList<>();
        for (int i = 0; i < answerCount; i++) {
            Name owner = name(buf, offset, length);
            if (owner == null || owner.end + 10 > length) break;
            int type = readShort(buf, owner.end);
            int rdLength = readShort(buf, owner.end + 8);
            int data = owner.end + 10;
            if (data + rdLength > length) break;
            if (type == 1 && rdLength == 4) {
                result.add(ipv4(buf, data));
            } else if (type == 28 && rdLength == 16) {
                result.add(ipv6(buf, data));
            }
            offset = data + rdLength;
        }
        return result;
    }

    private static Name name(byte[] buf, int start, int length) {
        if (start < 0 || start >= length) return null;
        StringBuilder value = new StringBuilder();
        int pos = start;
        int end = -1;
        int jumps = 0;
        boolean jumped = false;
        while (true) {
            if (pos >= length || jumps > 16) return null;
            int labelLength = buf[pos] & 0xFF;
            if (labelLength == 0) {
                pos++;
                if (!jumped) end = pos;
                break;
            }
            if ((labelLength & 0xC0) == 0xC0) {
                if (pos + 1 >= length) return null;
                int pointer = ((labelLength & 0x3F) << 8) | (buf[pos + 1] & 0xFF);
                if (pointer >= length) return null;
                if (!jumped) end = pos + 2;
                pos = pointer;
                jumped = true;
                jumps++;
                continue;
            }
            if (labelLength > 63 || pos + 1 + labelLength > length) return null;
            pos++;
            if (value.length() > 0) value.append('.');
            for (int i = 0; i < labelLength; i++) value.append((char) (buf[pos + i] & 0xFF));
            pos += labelLength;
        }
        return new Name(value.toString(), end);
    }

    private static String ipv4(byte[] buf, int offset) {
        return (buf[offset] & 0xFF) + "." + (buf[offset + 1] & 0xFF) + "."
                + (buf[offset + 2] & 0xFF) + "." + (buf[offset + 3] & 0xFF);
    }

    private static String ipv6(byte[] buf, int offset) {
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < 16; i += 2) {
            if (i > 0) value.append(':');
            int part = ((buf[offset + i] & 0xFF) << 8) | (buf[offset + i + 1] & 0xFF);
            value.append(Integer.toHexString(part));
        }
        return value.toString();
    }

    private static int readShort(byte[] buf, int offset) {
        return ((buf[offset] & 0xFF) << 8) | (buf[offset + 1] & 0xFF);
    }

    private static final class Name {
        final String value;
        final int end;

        Name(String value, int end) {
            this.value = value;
            this.end = end;
        }
    }
}
