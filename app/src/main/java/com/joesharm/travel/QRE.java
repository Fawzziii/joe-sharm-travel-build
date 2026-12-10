package com.joesharm.travel;

import java.util.HashMap;

public class QRE {

    final int[] DATAC = {0,16,28,44,64,86,108,124,154,182};
    final int[] ECB = {0,10,16,26,18,24,16,18,22,22};
    final int[][] BLK = {{0},{1,16},{1,28},{1,44},{2,32},{2,43},{4,27},{4,31},{2,38,2,39},{3,36,2,37}};
    final int[][] ALIGN = {{0},{},{6,18},{6,22},{6,26},{6,30},{6,34},{6,22,38},{6,24,42},{6,26,46}};
    final int[] EXP = new int[512];
    final int[] LOG = new int[256];
    {
        int x = 1;
        for (int i = 0; i < 255; i++) { EXP[i] = x; LOG[x] = i; x <<= 1; if (x > 255) x ^= 0x11D; }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }
    int gmul(int a, int b) { return (a == 0 || b == 0) ? 0 : EXP[LOG[a] + LOG[b]]; }
    int[] rsGen(int n) {
        int[] g = new int[]{1};
        for (int i = 0; i < n; i++) {
            int[] ng = new int[g.length + 1];
            for (int j = 0; j < g.length; j++) {
                ng[j] ^= g[j];
                ng[j + 1] ^= gmul(g[j], EXP[i]);
            }
            g = ng;
        }
        return g;
    }
    int[] rsRem(int[] data, int ecLen) {
        int[] gen = rsGen(ecLen);
        int[] rem = new int[ecLen];
        for (int i = 0; i < data.length; i++) {
            int f = data[i] ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) rem[j] ^= gmul(gen[j + 1], f);
        }
        return rem;
    }
    int[] dataCodewords(String text, int version) {
        byte[] raw = text.getBytes(java.nio.charset.Charset.forName("UTF-8"));
        int cap = DATAC[version];
        int[] res = new int[cap];
        int pos = 0, bitBuf = 0, bitCount = 0;
        bitBuf = (bitBuf << 4) | 4; bitCount += 4;
        bitBuf = (bitBuf << 8) | (raw.length & 0xFF); bitCount += 8;
        for (int i = 0; i < raw.length; i++) {
            bitBuf = (bitBuf << 8) | (raw[i] & 0xFF); bitCount += 8;
            while (bitCount >= 8 && pos < cap) { res[pos++] = (bitBuf >> (bitCount - 8)) & 0xFF; bitCount -= 8; }
        }
        int free = cap * 8 - (pos * 8 + bitCount);
        int t = Math.min(4, Math.max(0, free));
        bitBuf <<= t; bitCount += t;
        while (bitCount >= 8 && pos < cap) { res[pos++] = (bitBuf >> (bitCount - 8)) & 0xFF; bitCount -= 8; }
        if (bitCount > 0 && pos < cap) { res[pos++] = (bitBuf << (8 - bitCount)) & 0xFF; }
        int pad = 0xEC;
        while (pos < cap) { res[pos++] = pad; pad = (pad == 0xEC) ? 0x11 : 0xEC; }
        return res;
    }
    int[] codewords(String text, int version) {
        int[] data = dataCodewords(text, version);
        int[] b = BLK[version];
        int ecLen = ECB[version];
        java.util.ArrayList<int[]> dbs = new java.util.ArrayList<int[]>();
        java.util.ArrayList<int[]> ebs = new java.util.ArrayList<int[]>();
        int idx = 0;
        for (int g = 0; g < b.length; g += 2) {
            for (int k = 0; k < b[g]; k++) {
                int[] d = new int[b[g + 1]];
                System.arraycopy(data, idx, d, 0, b[g + 1]);
                idx += b[g + 1];
                dbs.add(d);
                ebs.add(rsRem(d, ecLen));
            }
        }
        int maxD = 0;
        for (int i = 0; i < dbs.size(); i++) maxD = Math.max(maxD, dbs.get(i).length);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < maxD; i++)
            for (int j = 0; j < dbs.size(); j++)
                if (i < dbs.get(j).length) bo.write(dbs.get(j)[i]);
        for (int i = 0; i < ecLen; i++)
            for (int j = 0; j < ebs.size(); j++) bo.write(ebs.get(j)[i]);
        byte[] out = bo.toByteArray();
        int[] cw = new int[out.length];
        for (int i = 0; i < out.length; i++) cw[i] = out[i] & 0xFF;
        return cw;
    }

    int pickVersion(String text) {
        int n = text.getBytes(java.nio.charset.Charset.forName("UTF-8")).length;
        for (int v = 1; v <= 9; v++) {
            int bits = 4 + 8 + n * 8;
            if (bits <= DATAC[v] * 8) return v;
        }
        return -1;
    }
    int[][] encode(String text, int maskForce, int[] info) {
        int version = pickVersion(text);
        if (version < 0) { info[0] = -1; return null; }
        int size = 17 + 4 * version;
        int[] cw = codewords(text, version);
        boolean[][] isFn = new boolean[size][size];
        int[][] base = new int[size][size];
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++) { base[r][c] = 0; isFn[r][c] = false; }

        // finders + separators
        int[][] fp = {{0,0},{0,size-7},{size-7,0}};
        for (int f = 0; f < 3; f++) {
            int r0 = fp[f][0], c0 = fp[f][1];
            for (int dr = -1; dr <= 7; dr++) {
                for (int dc = -1; dc <= 7; dc++) {
                    int r = r0 + dr, c = c0 + dc;
                    if (r < 0 || c < 0 || r >= size || c >= size) continue;
                    boolean dark;
                    if (dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6) {
                        int ar = Math.min(dr, 6 - dr), ac = Math.min(dc, 6 - dc);
                        int m = Math.min(ar, ac);
                        dark = (m == 0 || m == 2 || m == 3);
                    } else dark = false;
                    base[r][c] = dark ? 1 : 0;
                    isFn[r][c] = true;
                }
            }
        }
        // timing
        for (int i = 8; i < size - 8; i++) {
            int v = (i % 2 == 0) ? 1 : 0;
            base[6][i] = v; isFn[6][i] = true;
            base[i][6] = v; isFn[i][6] = true;
        }
        // alignment
        int[] al = ALIGN[version];
        for (int a = 0; a < al.length; a++) {
            for (int b = 0; b < al.length; b++) {
                int cr = al[a], cc = al[b];
                if ((cr == 6 && cc == 6) || (cr == 6 && cc == size - 7) || (cr == size - 7 && cc == 6)) continue;
                for (int dr = -2; dr <= 2; dr++) {
                    for (int dc = -2; dc <= 2; dc++) {
                        int m = Math.max(Math.abs(dr), Math.abs(dc));
                        base[cr + dr][cc + dc] = (m != 1) ? 1 : 0;
                        isFn[cr + dr][cc + dc] = true;
                    }
                }
            }
        }
        // dark module
        base[size - 8][8] = 1; isFn[size - 8][8] = true;
        // version info (v7+)
        if (version >= 7) {
            int vi = version << 12;
            int vb = vi;
            int poly = 0x1F25;
            for (int i = 17; i >= 12; i--) if (((vb >> i) & 1) == 1) vb ^= poly << (i - 12);
            int bits = vi | vb;
            for (int i = 0; i < 18; i++) {
                int bit = (bits >> i) & 1;
                int r1 = size - 11 + (i % 3), c1 = i / 3;
                int r2 = i / 3, c2 = size - 11 + (i % 3);
                base[r1][c1] = bit; isFn[r1][c1] = true;
                base[r2][c2] = bit; isFn[r2][c2] = true;
            }
        }
        // reserve format areas
        for (int i = 0; i < 9; i++) {
            if (!isFn[8][i]) { isFn[8][i] = true; }
            if (!isFn[i][8]) { isFn[i][8] = true; }
        }
        for (int i = 0; i < 8; i++) { isFn[8][size - 1 - i] = true; isFn[size - 1 - i][8] = true; }

        // data placement
        int totalBits = cw.length * 8;
        int bitIdx = 0;
        int dir = -1;
        for (int col = size - 1; col > 0; col -= 2) {
            if (col == 6) col--;
            for (int i = 0; i < size; i++) {
                int row = (dir == -1) ? (size - 1 - i) : i;
                for (int k = 0; k < 2; k++) {
                    int cc = col - k;
                    if (isFn[row][cc]) continue;
                    int bit = 0;
                    if (bitIdx < totalBits) bit = (cw[bitIdx >> 3] >> (7 - (bitIdx & 7))) & 1;
                    base[row][cc] = bit;
                    bitIdx++;
                }
            }
            dir = -dir;
        }

        int bestMask = 0, bestPen = Integer.MAX_VALUE;
        int[][] best = null;
        int start = (maskForce >= 0) ? maskForce : 0;
        int end = (maskForce >= 0) ? maskForce : 7;
        for (int mask = start; mask <= end; mask++) {
            int[][] m = new int[size][size];
            for (int r = 0; r < size; r++) for (int c = 0; c < size; c++) m[r][c] = base[r][c];
            for (int r = 0; r < size; r++) {
                for (int c = 0; c < size; c++) {
                    if (isFn[r][c]) continue;
                    boolean inv;
                    switch (mask) {
                        case 0: inv = ((r + c) % 2 == 0); break;
                        case 1: inv = (r % 2 == 0); break;
                        case 2: inv = (c % 3 == 0); break;
                        case 3: inv = ((r + c) % 3 == 0); break;
                        case 4: inv = ((r / 2 + c / 3) % 2 == 0); break;
                        case 5: inv = ((r * c) % 2 + (r * c) % 3 == 0); break;
                        case 6: inv = (((r * c) % 2 + (r * c) % 3) % 2 == 0); break;
                        default: inv = (((r + c) % 2 + (r * c) % 3) % 2 == 0); break;
                    }
                    if (inv) m[r][c] ^= 1;
                }
            }
            writeFormat(m, size, mask);
            int pen = penalty(m, size);
            if (pen < bestPen) { bestPen = pen; bestMask = mask; best = m; }
        }
        info[0] = version;
        info[1] = bestMask;
        return best;
    }

    void writeFormat(int[][] m, int size, int mask) {
        int data = mask; // EC level M = 0b00, so 5 bits = 0<<3 | mask
        int bch = data << 10;
        int poly = 0x537;
        for (int i = 14; i >= 10; i--) if (((bch >> i) & 1) == 1) bch ^= poly << (i - 10);
        int bits = ((data << 10) | bch) ^ 0x5412;
        for (int i = 0; i < 15; i++) {
            int bit = (bits >> (14 - i)) & 1;
            int r, c;
            if (i < 6) { r = 8; c = i; }
            else if (i == 6) { r = 8; c = 7; }
            else if (i == 7) { r = 8; c = 8; }
            else if (i == 8) { r = 7; c = 8; }
            else { r = 14 - i; c = 8; }
            m[r][c] = bit;
            if (i < 7) { r = size - 1 - i; c = 8; }
            else { r = 8; c = size - 15 + i; }
            m[r][c] = bit;
        }
    }

    int penalty(int[][] m, int size) {
        int p = 0;
        // rule 1 rows/cols
        for (int r = 0; r < size; r++) {
            int run = 1;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) run++;
                else { if (run >= 5) p += 3 + (run - 5); run = 1; }
            }
            if (run >= 5) p += 3 + (run - 5);
        }
        for (int c = 0; c < size; c++) {
            int run = 1;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) run++;
                else { if (run >= 5) p += 3 + (run - 5); run = 1; }
            }
            if (run >= 5) p += 3 + (run - 5);
        }
        // rule 2 2x2
        for (int r = 0; r < size - 1; r++)
            for (int c = 0; c < size - 1; c++)
                if (m[r][c] == m[r][c + 1] && m[r][c] == m[r + 1][c] && m[r][c] == m[r + 1][c + 1]) p += 3;
        // rule 3 patterns
        int[] p1 = {1,0,1,1,1,0,1,0,0,0,0};
        int[] p2 = {0,0,0,0,1,0,1,1,1,0,1};
        for (int r = 0; r < size; r++) {
            for (int c = 0; c <= size - 11; c++) {
                boolean a = true, b = true;
                for (int k = 0; k < 11; k++) {
                    if (m[r][c + k] != p1[k]) a = false;
                    if (m[r][c + k] != p2[k]) b = false;
                }
                if (a) p += 40;
                if (b) p += 40;
            }
        }
        for (int c = 0; c < size; c++) {
            for (int r = 0; r <= size - 11; r++) {
                boolean a = true, b = true;
                for (int k = 0; k < 11; k++) {
                    if (m[r + k][c] != p1[k]) a = false;
                    if (m[r + k][c] != p2[k]) b = false;
                }
                if (a) p += 40;
                if (b) p += 40;
            }
        }
        // rule 4
        int dark = 0;
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++) if (m[r][c] == 1) dark++;
        int total = size * size;
        int pct = dark * 100 / total;
        int k = Math.abs(pct - 50) / 5;
        p += k * 10;
        return p;
    }
}

