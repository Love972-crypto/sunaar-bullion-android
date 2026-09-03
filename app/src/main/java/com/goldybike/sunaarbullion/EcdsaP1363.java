package com.goldybike.sunaarbullion;

import java.util.Arrays;

public final class EcdsaP1363 {
    private EcdsaP1363() {}

    public static byte[] derToP1363(byte[] der, int componentSize) {
        if (der == null || componentSize <= 0) throw new IllegalArgumentException("Invalid signature");
        Cursor cursor = new Cursor(der);
        if (cursor.readByte() != 0x30) throw new IllegalArgumentException("ECDSA signature is not a sequence");
        int sequenceLength = cursor.readLength();
        if (sequenceLength != cursor.remaining()) throw new IllegalArgumentException("ECDSA sequence length is invalid");
        byte[] r = cursor.readInteger();
        byte[] s = cursor.readInteger();
        if (cursor.remaining() != 0) throw new IllegalArgumentException("ECDSA signature has trailing data");
        byte[] output = new byte[componentSize * 2];
        copyUnsigned(r, output, 0, componentSize);
        copyUnsigned(s, output, componentSize, componentSize);
        return output;
    }

    private static void copyUnsigned(byte[] integer, byte[] output, int offset, int size) {
        int start = 0;
        while (start < integer.length - 1 && integer[start] == 0) start += 1;
        int length = integer.length - start;
        if (length > size) {
            throw new IllegalArgumentException("ECDSA component is out of range");
        }
        System.arraycopy(integer, start, output, offset + size - length, length);
    }

    private static final class Cursor {
        private final byte[] data;
        private int offset;

        Cursor(byte[] data) {
            this.data = Arrays.copyOf(data, data.length);
        }

        int remaining() {
            return data.length - offset;
        }

        int readByte() {
            if (remaining() < 1) throw new IllegalArgumentException("Truncated DER signature");
            return data[offset++] & 0xff;
        }

        int readLength() {
            int first = readByte();
            if ((first & 0x80) == 0) return first;
            int byteCount = first & 0x7f;
            if (byteCount < 1 || byteCount > 2 || remaining() < byteCount) {
                throw new IllegalArgumentException("Invalid DER length");
            }
            int length = 0;
            for (int index = 0; index < byteCount; index++) length = (length << 8) | readByte();
            if (length < 128) throw new IllegalArgumentException("Non-minimal DER length");
            return length;
        }

        byte[] readInteger() {
            if (readByte() != 0x02) throw new IllegalArgumentException("Expected DER integer");
            int length = readLength();
            if (length < 1 || length > remaining()) throw new IllegalArgumentException("Invalid DER integer length");
            byte[] integer = Arrays.copyOfRange(data, offset, offset + length);
            offset += length;
            if ((integer[0] & 0x80) != 0) throw new IllegalArgumentException("Negative DER integer");
            if (integer.length > 1 && integer[0] == 0 && (integer[1] & 0x80) == 0) {
                throw new IllegalArgumentException("Non-minimal DER integer");
            }
            return integer;
        }
    }
}
