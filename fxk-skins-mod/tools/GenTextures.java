import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Procedural texture generator for FXK Skins.
 * Usage: java GenTextures <outputTexturesDir> <baseArmorDir>
 * baseArmorDir must contain humanoid/{diamond,netherite}.png and humanoid_leggings/{diamond,netherite}.png
 * extracted from the vanilla client jar.
 */
public final class GenTextures {

    // ------------------------------------------------------------------
    // Tiny pixel canvas
    // ------------------------------------------------------------------
    static final class Cv {
        final int w, h;
        final int[] px;

        Cv(int w, int h) {
            this.w = w;
            this.h = h;
            this.px = new int[w * h];
        }

        static int rgb(int v) {
            return 0xFF000000 | (v & 0xFFFFFF);
        }

        static int argb(int a, int rgb) {
            return ((a & 0xFF) << 24) | (rgb & 0xFFFFFF);
        }

        static int r(int c) { return (c >> 16) & 0xFF; }
        static int g(int c) { return (c >> 8) & 0xFF; }
        static int b(int c) { return c & 0xFF; }
        static int a(int c) { return (c >>> 24) & 0xFF; }

        static int mix(int c1, int c2, double t) {
            t = Math.max(0.0, Math.min(1.0, t));
            int na = (int) Math.round(a(c1) + (a(c2) - a(c1)) * t);
            int nr = (int) Math.round(r(c1) + (r(c2) - r(c1)) * t);
            int ng = (int) Math.round(g(c1) + (g(c2) - g(c1)) * t);
            int nb = (int) Math.round(b(c1) + (b(c2) - b(c1)) * t);
            return (na << 24) | (nr << 16) | (ng << 8) | nb;
        }

        static int scale(int c, double f) {
            int nr = (int) Math.round(r(c) * f);
            int ng = (int) Math.round(g(c) * f);
            int nb = (int) Math.round(b(c) * f);
            return (a(c) << 24) | (Math.min(255, nr) << 16) | (Math.min(255, ng) << 8) | Math.min(255, nb);
        }

        void set(int x, int y, int c) {
            if (x < 0 || y < 0 || x >= w || y >= h) return;
            px[y * w + x] = a(c) == 0 ? 0 : c;
        }

        void setIfEmpty(int x, int y, int c) {
            if (x < 0 || y < 0 || x >= w || y >= h) return;
            if (px[y * w + x] == 0) px[y * w + x] = c;
        }

        int get(int x, int y) {
            if (x < 0 || y < 0 || x >= w || y >= h) return 0;
            return px[y * w + x];
        }

        void circle(double cx, double cy, double rad, int c) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (Math.hypot(x - cx, y - cy) <= rad) set(x, y, c);
                }
            }
        }

        void rect(int x0, int y0, int x1, int y1, int c) {
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) set(x, y, c);
            }
        }

        void line(int x0, int y0, int x1, int y1, int c) {
            int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0);
            int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
            int err = dx - dy;
            int guard = 0;
            while (guard++ < 256) {
                set(x0, y0, c);
                if (x0 == x1 && y0 == y1) break;
                int e2 = 2 * err;
                if (e2 > -dy) { err -= dy; x0 += sx; }
                if (e2 < dx) { err += dx; y0 += sy; }
            }
        }

        void outline(int color) {
            int[] copy = px.clone();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (copy[y * w + x] != 0) continue;
                    boolean near = (x > 0 && copy[y * w + x - 1] != 0)
                            || (x < w - 1 && copy[y * w + x + 1] != 0)
                            || (y > 0 && copy[(y - 1) * w + x] != 0)
                            || (y < h - 1 && copy[(y + 1) * w + x] != 0);
                    if (near) px[y * w + x] = color;
                }
            }
        }

        /** Generic bevel shading for a filled silhouette: top/left edges brighter, bottom/right darker. */
        void bevel(int base, int light, int dark) {
            int[] copy = px.clone();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = copy[y * w + x];
                    if (c == 0) continue;
                    boolean top = y > 0 && copy[(y - 1) * w + x] == 0;
                    boolean left = x > 0 && copy[y * w + x - 1] == 0;
                    boolean bottom = y < h - 1 && copy[(y + 1) * w + x] == 0;
                    boolean right = x < w - 1 && copy[y * w + x + 1] == 0;
                    if (top || left) set(x, y, light);
                    else if (bottom || right) set(x, y, dark);
                    else set(x, y, base);
                }
            }
        }

        void ascii(String[] rows, String palette, int... colors) {
            Map<Character, Integer> map = new HashMap<>();
            for (int i = 0; i < palette.length() && i < colors.length; i++) {
                map.put(palette.charAt(i), colors[i]);
            }
            for (int y = 0; y < rows.length && y < h; y++) {
                String row = rows[y];
                for (int x = 0; x < row.length() && x < w; x++) {
                    Integer c = map.get(row.charAt(x));
                    if (c != null) set(x, y, c);
                }
            }
        }

        void write(File file) throws Exception {
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, w, h, px, 0, w);
            ImageIO.write(img, "png", file);
        }
    }

    static File OUT;

    static void out(String rel, Cv cv) throws Exception {
        cv.write(new File(OUT, rel));
        System.out.println("wrote " + rel);
    }

    // ------------------------------------------------------------------
    // Talismans (16x16 medallions)
    // ------------------------------------------------------------------
    static final String[] G_HAMMER = {
            "########",
            "########",
            "...##...",
            "...##...",
            "...##...",
            "...##...",
            "...##...",
            "...##..."
    };
    static final String[] G_SWORD = {
            "......##",
            ".....##.",
            "....##..",
            "...##...",
            "..##....",
            ".##.....",
            "###.....",
            "##......"
    };
    static final String[] G_CROSSED = {
            "##....##",
            ".##..##.",
            "..####..",
            "...##...",
            "...##...",
            "..####..",
            ".##..##.",
            "##....##"
    };
    static final String[] G_CROWN = {
            "#..#..#.",
            "#..#..#.",
            "##.#.##.",
            "########",
            "########",
            "########",
            "........",
            "........"
    };
    static final String[] G_FLAME = {
            "...##...",
            "...##...",
            "..###...",
            "..####..",
            ".#####..",
            ".######.",
            "########",
            ".######."
    };
    static final String[] G_SPIRAL = {
            ".######.",
            "##....##",
            "#..##..#",
            "#.#..#.#",
            "#.#.##.#",
            "#..##..#",
            "##....##",
            ".######."
    };
    static final String[] G_MOON = {
            "..####..",
            ".###....",
            "###.....",
            "###.....",
            "###.....",
            "###.....",
            ".###....",
            "..####.."
    };
    static final String[] G_DEMON = {
            "##....##",
            "###..###",
            ".######.",
            ".#.##.#.",
            ".######.",
            "..####..",
            "..####..",
            "...##..."
    };

    static void talisman(String file, int dark, int mid, int light, int rimDark, int rimMid, int rimLight,
                         int glyphColor, String[] glyph, double loopTilt) throws Exception {
        Cv c = new Cv(16, 16);
        int dk = Cv.rgb(dark), md = Cv.rgb(mid), lt = Cv.rgb(light);
        int rdk = Cv.rgb(rimDark), rmd = Cv.rgb(rimMid), rlt = Cv.rgb(rimLight);
        // Loop on top
        double lx = 7.5 + loopTilt, ly = 1.7;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double d = Math.hypot(x - lx, y - ly);
                if (d <= 2.05 && d >= 1.0) {
                    c.set(x, y, (x - lx + y - ly) < -0.5 ? rlt : rmd);
                }
            }
        }
        // Medallion
        double cx = 7.5, cy = 8.8;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dd = Math.hypot(x - cx, y - cy);
                if (dd <= 7.6) {
                    if (dd > 6.75) {
                        c.set(x, y, rdk);
                    } else if (dd > 5.85) {
                        boolean hi = (x - cx) + (y - cy) < -1.5;
                        c.set(x, y, hi ? rlt : rmd);
                    } else {
                        double hl = 1.0 - Math.hypot(x - 5.4, y - 6.4) / 6.6;
                        int col;
                        if (hl > 0.62) col = Cv.mix(md, lt, (hl - 0.62) / 0.38);
                        else col = Cv.mix(dk, md, hl / 0.62);
                        c.set(x, y, col);
                    }
                }
            }
        }
        // Glyph with drop shadow
        int gx = 4, gy = 5;
        int shadow = Cv.argb(160, 0x000000);
        for (int y = 0; y < glyph.length; y++) {
            for (int x = 0; x < glyph[y].length(); x++) {
                if (glyph[y].charAt(x) == '#' && c.get(gx + x + 1, gy + y + 1) != 0) {
                    c.set(gx + x + 1, gy + y + 1, shadow);
                }
            }
        }
        for (int y = 0; y < glyph.length; y++) {
            for (int x = 0; x < glyph[y].length(); x++) {
                if (glyph[y].charAt(x) == '#') c.set(gx + x, gy + y, Cv.rgb(glyphColor));
            }
        }
        c.outline(rdk);
        out("item/" + file + ".png", c);
    }

    static void genTalismans() throws Exception {
        // Krushitel - orange/red, hammer
        talisman("talisman_krushitel", 0x7A1A05, 0xFF6A1E, 0xFFD08A, 0x2A0A04, 0x8A4A1E, 0xFFB060, 0xFFF2C8, G_HAMMER, 0);
        // Karatel - crimson/purple, sword
        talisman("talisman_karatel", 0x4A0620, 0xC81E4A, 0xFF9AB8, 0x1E0410, 0x7A2A4A, 0xFF7A9A, 0xFFFFFFFF, G_SWORD, 0);
        // Razdor - magenta/cyan, crossed swords
        talisman("talisman_razdor", 0x3A0A4A, 0xC82ED8, 0xFFB0FF, 0x160420, 0x5A2A8A, 0xFF6AF0, 0xFFF2C8, G_CROSSED, 0);
        // Tiran - gold/dark red, crown
        talisman("talisman_tiran", 0x5A2A05, 0xFFB52E, 0xFFF0A0, 0x241002, 0x8A5A12, 0xFFD870, 0xFFFFFFFF, G_CROWN, 0);
        // Yarost - fire, flame
        talisman("talisman_yarost", 0x7A1405, 0xFF4A1E, 0xFFE07A, 0x260802, 0x9A3A12, 0xFFA040, 0xFFFFE8, G_FLAME, 0);
        // Vihr - teal/cyan, spiral
        talisman("talisman_vihr", 0x053A4A, 0x1EC8D8, 0xB8F8FF, 0x031A24, 0x1A6A8A, 0x6AF0FF, 0xFFFFFFFF, G_SPIRAL, 0);
        // Mrak - dark violet, crescent
        talisman("talisman_mrak", 0x0E0820, 0x3A2A7A, 0x9A8AE8, 0x06040E, 0x251A4A, 0x7A6AD8, 0xFFE8FF, G_MOON, 0);
        // Demon - dark red/black, horns/skull
        talisman("talisman_demon", 0x2A0404, 0x8A1010, 0xFF6A5A, 0x0E0202, 0x4A0A0A, 0xFF3B3B, 0xFFD8C8, G_DEMON, 0);
    }

    // ------------------------------------------------------------------
    // Swords (16x16 diagonal blades)
    // ------------------------------------------------------------------
    static void sword(String file, int outline, int bladeMain, int bladeLight, int bladeDark,
                      int guard, int guardLight, int handle, int pommel) throws Exception {
        Cv c = new Cv(16, 16);
        int o = Cv.rgb(outline), m = Cv.rgb(bladeMain), l = Cv.rgb(bladeLight), d = Cv.rgb(bladeDark);
        int gA = Cv.rgb(guard), gL = Cv.rgb(guardLight), hB = Cv.rgb(handle), pm = Cv.rgb(pommel);
        // Blade: diagonals sum 13..16
        for (int y = 0; y <= 12; y++) {
            int xr = 15 - y;      // right column (main)
            int xl = 14 - y;      // left column
            if (y >= 1) c.set(xr + 1, y, o);
            if (y >= 2) c.set(xl - 1, y, d);
            if (xr >= 0) c.set(xr, y, y <= 2 ? l : m);
            if (xl >= 0) c.set(xl, y, y <= 1 ? l : m);
        }
        // Soft brightness gradient along blade
        for (int y = 0; y <= 10; y++) {
            int xr = 15 - y;
            if (y >= 3 && y <= 8) c.set(xr, y, Cv.mix(m, l, 0.35));
        }
        // Sparkles
        c.set(12, 3, Cv.rgb(bladeLight));
        c.set(7, 8, Cv.rgb(bladeLight));
        // Guard: perpendicular bar
        int[] gx = {1, 2, 3, 4, 5};
        int[] gy = {9, 10, 11, 12, 13};
        for (int i = 0; i < gx.length; i++) {
            c.set(gx[i], gy[i], i <= 1 ? gL : gA);
            // outline around guard
            c.setIfEmpty(gx[i] + 1, gy[i], o);
            c.setIfEmpty(gx[i], gy[i] - 1, o);
        }
        // Handle
        c.set(1, 12, Cv.scale(hB, 0.7));
        c.set(2, 12, hB);
        c.set(3, 12, o);
        c.set(0, 13, Cv.scale(hB, 0.7));
        c.set(1, 13, hB);
        c.set(2, 13, o);
        c.set(0, 14, hB);
        c.set(1, 14, o);
        c.set(0, 15, pm);
        c.set(1, 15, o);
        out("item/" + file + ".png", c);
    }

    static void genSwords() throws Exception {
        sword("sword_blood", 0x2A0306, 0xC81E2A, 0xFF8A8A, 0x7A0E18, 0x8A1018, 0xFF6B6B, 0x3A0A0E, 0xFF3B3B);
        sword("sword_frost", 0x0E2E4A, 0x6FD0FF, 0xF0FBFF, 0x3A8AC0, 0x2C6E9E, 0xC8F4FF, 0x16324A, 0x9FE8FF);
        sword("sword_neon", 0x04222A, 0x19F0E0, 0xE0FFFB, 0x0AB0B8, 0xC82ED8, 0xFF9AF8, 0x101828, 0xFF3DF2);
        sword("sword_gold", 0x3A2405, 0xFFC83D, 0xFFF6C8, 0xC08A1E, 0xB87A12, 0xFFE38A, 0x4A2E08, 0xFFE38A);
        sword("sword_void", 0x120626, 0x8A5CFF, 0xE8DCFF, 0x5A2EC8, 0x4A1E9E, 0xC9A8FF, 0x1A1030, 0xB07CFF);
    }

    // ------------------------------------------------------------------
    // Weapons: mace + trident (16x16)
    // ------------------------------------------------------------------
    static void mace(String file, int outline, int metal, int metalLight, int metalDark,
                     int accent, int accentLight, int handle) throws Exception {
        Cv c = new Cv(16, 16);
        int o = Cv.rgb(outline), m = Cv.rgb(metal), l = Cv.rgb(metalLight), d = Cv.rgb(metalDark);
        int a = Cv.rgb(accent), al = Cv.rgb(accentLight), hb = Cv.rgb(handle);
        // Handle diagonal (2px wide)
        for (int i = 0; i <= 9; i++) {
            int x = 1 + i, y = 14 - i;
            c.set(x, y, hb);
            if (x - 1 >= 0) c.set(x - 1, y, Cv.scale(hb, 0.65));
        }
        // Pommel
        c.circle(1.0, 14.5, 1.3, a);
        // Head
        double hx = 11.2, hy = 4.6;
        c.circle(hx, hy, 4.1, m);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dd = Math.hypot(x - hx, y - hy);
                if (dd <= 4.1) {
                    double hl = 1.0 - Math.hypot(x - (hx - 1.4), y - (hy - 1.4)) / 4.6;
                    int col;
                    if (hl > 0.55) col = Cv.mix(m, l, (hl - 0.55) / 0.45);
                    else col = Cv.mix(d, m, Math.max(0.0, hl) / 0.55);
                    c.set(x, y, col);
                }
            }
        }
        // Spikes / flanges
        int[] sx = {11, 12, 11, 12, 15, 15, 8, 8};
        int[] sy = {0, 0, 1, 1, 4, 5, 4, 5};
        for (int i = 0; i < sx.length; i++) c.set(sx[i], sy[i], i < 4 ? al : a);
        c.set(11, 2, al);
        c.set(15, 4, a);
        c.set(7, 4, a);
        c.set(7, 5, a);
        // Band between head and handle
        c.set(6, 8, a);
        c.set(7, 7, a);
        c.set(8, 6, al);
        c.outline(o);
        out("item/" + file + ".png", c);
    }

    static void trident(String file, int outline, int metal, int metalLight, int metalDark,
                        int accent, int accentLight) throws Exception {
        Cv c = new Cv(16, 16);
        int o = Cv.rgb(outline), m = Cv.rgb(metal), l = Cv.rgb(metalLight), d = Cv.rgb(metalDark);
        int a = Cv.rgb(accent), al = Cv.rgb(accentLight);
        // prongs
        for (int y = 0; y <= 6; y++) {
            c.set(3, y, y <= 1 ? al : m);
            c.set(2, y, y <= 1 ? a : d);
            c.set(12, y, y <= 1 ? al : m);
            c.set(13, y, y <= 1 ? a : d);
        }
        // center prong (wider)
        for (int y = 0; y <= 6; y++) {
            c.set(7, y, y <= 1 ? l : m);
            c.set(8, y, y <= 1 ? al : Cv.mix(m, d, 0.35));
        }
        // prong bases curve
        c.set(4, 5, m);
        c.set(4, 6, m);
        c.set(11, 5, m);
        c.set(11, 6, m);
        c.line(4, 5, 5, 6, m);
        c.line(11, 5, 10, 6, m);
        // crossbar
        for (int x = 2; x <= 13; x++) {
            c.set(x, 7, (x % 2 == 0) ? a : m);
            c.set(x, 8, d);
        }
        c.set(3, 7, al);
        c.set(12, 7, al);
        // shaft
        for (int y = 9; y <= 15; y++) {
            c.set(7, y, (y % 3 == 0) ? a : m);
            c.set(8, y, d);
            if (y == 13) {
                c.set(7, y, al);
                c.set(8, y, a);
            }
        }
        c.outline(o);
        out("item/" + file + ".png", c);
    }

    static void genWeapons() throws Exception {
        // styles: nether, frost, neon, gold
        mace("weapon_nether_mace", 0x1A0606, 0x8A2A1E, 0xFFB07A, 0x4A120E, 0xFF6A1E, 0xFFE0A0, 0x3A1A10);
        trident("weapon_nether_trident", 0x1A0606, 0x8A2A1E, 0xFFB07A, 0x4A120E, 0xFF6A1E, 0xFFE0A0);
        mace("weapon_frost_mace", 0x0E2E4A, 0x6FD0FF, 0xF0FBFF, 0x3A8AC0, 0x2C6E9E, 0xC8F4FF, 0x1A3A56);
        trident("weapon_frost_trident", 0x0E2E4A, 0x6FD0FF, 0xF0FBFF, 0x3A8AC0, 0x2C6E9E, 0xC8F4FF);
        mace("weapon_neon_mace", 0x04222A, 0x19F0E0, 0xE0FFFB, 0x0AB0B8, 0xFF3DF2, 0xFFB0FA, 0x141C2E);
        trident("weapon_neon_trident", 0x04222A, 0x19F0E0, 0xE0FFFB, 0x0AB0B8, 0xFF3DF2, 0xFFB0FA);
        mace("weapon_gold_mace", 0x3A2405, 0xFFC83D, 0xFFF6C8, 0xC08A1E, 0xB87A12, 0xFFE38A, 0x4A2E08);
        trident("weapon_gold_trident", 0x3A2405, 0xFFC83D, 0xFFF6C8, 0xC08A1E, 0xB87A12, 0xFFE38A);
    }

    // ------------------------------------------------------------------
    // Food and resource art
    // ------------------------------------------------------------------
    static final String[] APPLE = {
            "................",
            ".......bb.......",
            "......bb......ll",
            ".....bbbb....l..",
            "....rRRrrrr.ll..",
            "...rRRrrrrrrrr..",
            "..rRRrrrrrrrrrd.",
            "..rRrrrrrrrrrrd.",
            "..rrrrrrrrrrrrd.",
            "..rrrrrrrrrrrrd.",
            "..rrrrrrrrrrrdd.",
            "...rrrrrrrrrrd..",
            "...rrrrrrrrrrd..",
            "....rrrrrrrdd...",
            ".....rr..rr.....",
            "................"
    };

    static final String[] CARROT = {
            "..........gg....",
            ".........gGgg...",
            "........gGgggg..",
            ".......gg.gg....",
            "........oorr....",
            ".......oorrrr...",
            "......oorrrr....",
            ".....oorrrr.....",
            "....oRRrrrd.....",
            "...oRRrrrrd.....",
            "..ooRrrrd.......",
            "..oorrrd........",
            ".oorrd..........",
            ".oord...........",
            "..oo............",
            "................"
    };

    static final String[] CHORUS = {
            "........gg......",
            ".......gg.......",
            "......Pppp......",
            ".....Pppppp.....",
            "....Pppppppp....",
            "...Pppppppppd...",
            "...Ppppppppdd...",
            "...pppppppppd...",
            "....pppppppdd...",
            ".....pppppdd....",
            "......ppppd.....",
            ".......ppd......",
            ".......ppd......",
            "......ppppd.....",
            ".....ppppppd....",
            "......ppppd....."
    };

    static void apple(String file, int stem, int leaf, int leafLight, int main, int light, int dark, boolean enchanted) throws Exception {
        Cv c = new Cv(16, 16);
        c.ascii(APPLE, "bRrdgl", Cv.rgb(stem), Cv.rgb(light), Cv.rgb(main), Cv.rgb(dark), Cv.rgb(leaf), Cv.rgb(leafLight));
        if (enchanted) {
            int glint = Cv.rgb(0xD8A8FF);
            int glint2 = Cv.rgb(0x8A5CFF);
            c.set(4, 6, glint);
            c.set(5, 5, glint);
            c.set(10, 9, glint);
            c.set(11, 8, glint);
            c.set(7, 11, glint2);
            c.set(8, 10, glint2);
            c.set(13, 4, glint);
        }
        c.outline(Cv.rgb(0x2A0A08));
        out("item/" + file + ".png", c);
    }

    static void carrot(String file, int leaf, int leafLight, int main, int light, int dark, int outline) throws Exception {
        Cv c = new Cv(16, 16);
        c.ascii(CARROT, "gGorRd", Cv.rgb(leaf), Cv.rgb(leafLight), Cv.rgb(outline), Cv.rgb(main), Cv.rgb(light), Cv.rgb(dark));
        out("item/" + file + ".png", c);
    }

    static void chorus(String file) throws Exception {
        Cv c = new Cv(16, 16);
        c.ascii(CHORUS, "gPpd", Cv.rgb(0x3A7A5A), Cv.rgb(0xF0C8FF), Cv.rgb(0xB06AD8), Cv.rgb(0x5A2A7A));
        c.outline(Cv.rgb(0x1E0A2A));
        out("item/" + file + ".png", c);
    }

    static void glowBerries(String file) throws Exception {
        Cv c = new Cv(16, 16);
        int leaf = Cv.rgb(0x2E8B4A), leafL = Cv.rgb(0x7DFFA0), vine = Cv.rgb(0x1E4A2A);
        int main = Cv.rgb(0xFFB52E), light = Cv.rgb(0xFFF6C8), dark = Cv.rgb(0xC86A12);
        // vine
        c.line(7, 3, 4, 8, vine);
        c.line(8, 3, 11, 8, vine);
        c.line(8, 3, 8, 6, vine);
        // leaves
        c.set(5, 2, leafL); c.set(4, 2, leaf); c.set(3, 1, leaf); c.set(5, 3, leaf);
        c.set(10, 2, leafL); c.set(11, 2, leaf); c.set(12, 1, leaf); c.set(9, 3, leaf);
        // berries
        double[][] berries = {{4.0, 10.5}, {11.5, 10.5}, {7.8, 6.8}};
        for (double[] b : berries) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double dd = Math.hypot(x - b[0], y - b[1]);
                    if (dd <= 2.6) {
                        double hl = 1.0 - Math.hypot(x - (b[0] - 0.8), y - (b[1] - 0.8)) / 2.8;
                        int col = hl > 0.62 ? Cv.mix(main, light, (hl - 0.62) / 0.38) : Cv.mix(dark, main, Math.max(0.0, hl) / 0.62);
                        c.set(x, y, col);
                    }
                }
            }
        }
        c.outline(Cv.rgb(0x2A1A05));
        out("item/" + file + ".png", c);
    }

    static final String[] STAR = {
            ".......oo.......",
            ".......HH.......",
            "......HLHH......",
            "......HLHH......",
            ".....HHLHHH.....",
            "....HHHLHHHH....",
            ".ooHHHHLHHHHHoo.",
            ".HHLHHLLLLHHLHH.",
            ".HHLLHLLLLHLLHH.",
            ".ooHHHHLHHHHHoo.",
            "....HHHLHHHH....",
            ".....HHLHHH.....",
            "......HLHH......",
            "......HLHH......",
            ".......HH.......",
            ".......oo......."
    };

    static final String[] INGOT = {
            "................",
            "................",
            "................",
            "....oooooooo....",
            "...oHHHHHHHHo...",
            "..oHHLLLLLLHHo..",
            ".oHHLLLLLLLLHHo.",
            "oHHHLLLLLLLLHHHo",
            "oHHLLLLLLLLLLHHo",
            "oHLLLLLLLLLLLLHo",
            "oddddddddddddddo",
            ".oddddddddddddo.",
            "..oddddddddddo..",
            "...oooooooooo...",
            "................",
            "................"
    };

    static final String[] SCRAP = {
            "................",
            "..........oo....",
            ".........oHHo...",
            "....oo..oHHho...",
            "...oHHooHHhho...",
            "..oHHHhHHHho....",
            "..oHHHHHHHho....",
            "...oHHHHHHo.....",
            "....oHHHhHo.....",
            "...ooHHHHho.....",
            "..oHHooHHho.....",
            "..oHho.oHo......",
            "..oHo...oo......",
            "..oo............",
            "................",
            "................"
    };

    static final String[] DEBRIS = {
            "................",
            "....oooooooo....",
            "...oHHHHHHHHo...",
            "..oHHhhhhHHHHo..",
            "..oHhHHHHhHHHo..",
            "..oHhHHHHHhHHo..",
            "..oHHhHHhHHHHo..",
            "..oHHHhhHHHHHo..",
            "..oHHHHHHHHHHo..",
            "..oHHhHHHHHHdo..",
            "..oHHHHHHHHddo..",
            "...oHHHHHHddo...",
            "....oooooooo....",
            "................",
            "................",
            "................"
    };

    static void netherStar(String file) throws Exception {
        Cv c = new Cv(16, 16);
        c.ascii(STAR, "oHL", Cv.rgb(0x3A2A5A), Cv.rgb(0xE8E0FF), Cv.rgb(0xFFFFFF));
        int spark = Cv.rgb(0xC8B8FF);
        c.set(1, 1, spark);
        c.set(14, 1, spark);
        c.set(1, 14, spark);
        c.set(14, 14, spark);
        out("item/" + file + ".png", c);
    }

    static void genItemsArt() throws Exception {
        apple("art_food_apple", 0x4A2E14, 0x2E8B4A, 0x8CFFA8, 0xE02A2A, 0xFF8A7A, 0x8A1010, false);
        apple("art_food_golden_apple", 0x5A3A10, 0x3A9A5A, 0xB8FFC8, 0xFFC83D, 0xFFF6C8, 0xB87A12, false);
        apple("art_food_enchanted_golden_apple", 0x5A3A10, 0x3A9A5A, 0xB8FFC8, 0xFFC83D, 0xFFF6C8, 0xA86A12, true);
        carrot("art_food_carrot", 0x2E8B4A, 0x8CFFA8, 0xFF8A1E, 0xFFC27A, 0xC85A10, 0x7A320A);
        carrot("art_food_golden_carrot", 0x3A9A5A, 0xC8FFD0, 0xFFC83D, 0xFFF6C8, 0xC08A1E, 0x7A4A08);
        chorus("art_food_chorus_fruit");
        glowBerries("art_food_glow_berries");

        // nether star
        netherStar("art_debris_nether_star");
        // ingot
        Cv ing = new Cv(16, 16);
        ing.ascii(INGOT, "oHLd", Cv.rgb(0x1A1216), Cv.rgb(0x5A4A52), Cv.rgb(0xA88AA0), Cv.rgb(0x2E242C));
        ing.set(5, 5, Cv.rgb(0xD8C8E8));
        ing.set(6, 5, Cv.rgb(0xD8C8E8));
        ing.set(4, 6, Cv.rgb(0xC8B8D8));
        out("item/art_debris_netherite_ingot.png", ing);
        // scrap
        Cv sc = new Cv(16, 16);
        sc.ascii(SCRAP, "oHhd", Cv.rgb(0x140E12), Cv.rgb(0x4A3A42), Cv.rgb(0x9A7A8A), Cv.rgb(0x2A1E26));
        sc.set(6, 4, Cv.rgb(0xC8A8C8));
        sc.outline(Cv.rgb(0x140E12));
        out("item/art_debris_netherite_scrap.png", sc);
        // ancient debris
        Cv db = new Cv(16, 16);
        db.ascii(DEBRIS, "oHhd", Cv.rgb(0x140E12), Cv.rgb(0x4A3A42), Cv.rgb(0x8A6A78), Cv.rgb(0x2A1E26));
        db.set(8, 6, Cv.rgb(0xFF9A5A));
        db.set(9, 7, Cv.rgb(0xFF6A2E));
        db.set(10, 9, Cv.rgb(0xFFB07A));
        db.outline(Cv.rgb(0x140E12));
        out("item/art_debris_ancient_debris.png", db);
    }

    // ------------------------------------------------------------------
    // Armor recolor (64x32)
    // ------------------------------------------------------------------
    static void recolorArmor(File baseFile, File outFile, int dark, int mid, int light) throws Exception {
        BufferedImage src = ImageIO.read(baseFile);
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int dk = dark & 0xFFFFFF, md = mid & 0xFFFFFF, lt = light & 0xFFFFFF;
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int p = src.getRGB(x, y);
                int a = (p >>> 24) & 0xFF;
                if (a == 0) {
                    dst.setRGB(x, y, 0);
                    continue;
                }
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                double lum = (0.30 * r + 0.59 * g + 0.11 * b) / 255.0;
                int col;
                if (lum < 0.5) col = mixRgb(dk, md, lum / 0.5);
                else col = mixRgb(md, lt, (lum - 0.5) / 0.5);
                dst.setRGB(x, y, (a << 24) | col);
            }
        }
        File parent = outFile.getParentFile();
        if (parent != null) parent.mkdirs();
        ImageIO.write(dst, "png", outFile);
    }

    static int mixRgb(int a, int b, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int r = (int) Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = (int) Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static void genArmor(File baseDir) throws Exception {
        String[] names = {"ruby", "frost", "gold", "emerald", "void", "neon", "blood"};
        int[][] palettes = {
                {0x3A0510, 0xC81E3A, 0xFF9AA8},   // ruby
                {0x123A5C, 0x6FD0FF, 0xF0FBFF},   // frost
                {0x5A3A05, 0xFFC83D, 0xFFF6C8},   // gold
                {0x064A2A, 0x1FD86A, 0xB8FFD0},   // emerald
                {0x120A2A, 0x6A3DE0, 0xD8C8FF},   // void
                {0x052B33, 0x19F0E0, 0xF0FFFD},   // neon
                {0x1A0306, 0xB0101C, 0xFF8A8A}    // blood
        };
        for (int i = 0; i < names.length; i++) {
            String base = (names[i].equals("void") || names[i].equals("blood")) ? "netherite" : "diamond";
            int[] p = palettes[i];
            for (String layer : new String[]{"humanoid", "humanoid_leggings"}) {
                File src = new File(baseDir, layer + "/" + base + ".png");
                File dst = new File(OUT, "entity/equipment/" + layer + "/" + names[i] + ".png");
                recolorArmor(src, dst, p[0], p[1], p[2]);
                System.out.println("wrote entity/equipment/" + layer + "/" + names[i] + ".png");
            }
        }
    }

    // ------------------------------------------------------------------
    // Fire overlays (32x32 RGBA, horizontally tileable)
    // ------------------------------------------------------------------
    static void fire(String file, int light, int mid, int dark, double seedShift) throws Exception {
        Cv c = new Cv(32, 32);
        int lt = Cv.rgb(light), md = Cv.rgb(mid), dk = Cv.rgb(dark);
        for (int y = 0; y < 32; y++) {
            double ny = y / 31.0; // 0 top, 1 bottom
            for (int x = 0; x < 32; x++) {
                double tx = (x + 0.5) / 32.0;
                double n1 = 0.5 + 0.25 * Math.sin(2 * Math.PI * tx + y * 0.28 + seedShift)
                        + 0.15 * Math.sin(2 * Math.PI * 2 * tx - y * 0.47 + seedShift * 2)
                        + 0.10 * Math.sin(2 * Math.PI * 3 * tx + y * 0.19);
                double n2 = 0.5 + 0.5 * Math.sin(2 * Math.PI * 5 * tx + y * 0.9 + n1 * 4);
                double tongues = ny * 1.25 + (n1 - 0.5) * 0.95 + (n2 - 0.5) * 0.22;
                double alpha = clamp((tongues - 0.48) * 3.0, 0, 1) * (0.30 + 0.70 * ny);
                if (alpha <= 0.02) continue;
                double t = clamp((tongues - 0.55) / 0.65, 0, 1);
                int col;
                if (t < 0.5) col = Cv.mix(dk, md, t / 0.5);
                else col = Cv.mix(md, lt, (t - 0.5) / 0.5);
                int a = (int) Math.round(alpha * 235);
                c.set(x, y, Cv.argb(a, col & 0xFFFFFF));
            }
        }
        out("fire/" + file + ".png", c);
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static void genFire() throws Exception {
        fire("fire_red", 0xFFE08A, 0xFF7A1E, 0xC81E0A, 0.0);
        fire("fire_blue", 0xE0FAFF, 0x3DB8FF, 0x1030C8, 1.3);
        fire("fire_green", 0xE8FFC8, 0x4DFF5A, 0x0E8A2A, 2.1);
        fire("fire_purple", 0xFFD8FF, 0xB45CFF, 0x5A1EC8, 3.4);
        fire("fire_white", 0xFFFFFF, 0xE0E6F0, 0x9AA6C0, 4.7);
        fire("fire_rainbow", 0xFFFFFF, 0xE8E8E8, 0xB0B0B0, 5.6);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: GenTextures <outTexturesDir> <baseArmorDir>");
            System.exit(1);
        }
        OUT = new File(args[0]);
        OUT.mkdirs();
        genTalismans();
        genSwords();
        genWeapons();
        genItemsArt();
        genArmor(new File(args[1]));
        genFire();
        System.out.println("done");
    }
}
