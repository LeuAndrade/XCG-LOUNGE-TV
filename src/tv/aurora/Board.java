package tv.aurora;

import static tv.aurora.Store.*;

import android.graphics.*;
import android.os.*;
import android.text.*;
import android.view.*;
import java.util.*;

final class Board extends View {
  static final int HOME = 0,
      GRID = 1,
      FAV = 2,
      DETAIL = 3,
      LOGIN = 4,
      SET = 5,
      GUIDE = 6,
      SOCIAL = 7,
      QUEUE = 8,
      PHOTO = 9,
      SHOP = 10,
      ABOUT = 11,
      PLAY = 12;
  static final int BG = 0xff080d10,
      SOFT = 0xffb0bec1,
      WHITE = 0xfff7faf9,
      GREEN = 0xff78f3b4,
      DARK = 0xff09281f,
      GRAY = 0xff1e292d;
  static final String[] icons = {
    "M3 10 L12 3 L21 10 V21 H15 V14 H9 V21 H3 Z",
    "M4 4 H10 V10 H4 Z M14 4 H20 V10 H14 Z M4 14 H10 V20 H4 Z M14 14 H20 V20 H14 Z",
    "M5 4 H19 V21 L12 16 L5 21 Z",
    "M16 16 L21 21 M17 10 A7 7 0 1 1 3 10 A7 7 0 1 1 17 10",
    "M2 7 H22 M2 17 H22 M8 4 V10 M16 14 V20",
    "M8 7 A4 4 0 1 1 16 7 A4 4 0 1 1 8 7 M4 21 V19 Q4 14 12 14 Q20 14 20 19 V21",
    "M4 5 H20 Q22 5 22 7 V17 Q22 19 20 19 H4 Q2 19 2 17 V7 Q2 5 4 5 M6 10 H10 M8 8 V12 M15 12 H16"
        + " M18 9 H19",
    "M4 4 H20 V17 H11 L5 21 V17 H3 V4 Z M7 9 H16 M7 13 H13",
    "M3 20 V13 M10 20 V5 M17 20 V9 M22 20 H1",
    "M3 9 Q12 1 21 9 M6 13 Q12 7 18 13 M9 16 Q12 13 15 16 M12 19 V20",
    "M3 4 H21 V17 H3 Z M8 21 H16 M12 17 V21",
    "M6 4 H18 V10 Q18 16 12 16 Q6 16 6 10 Z M6 6 H2 Q2 12 6 12 M18 6 H22 Q22 12 18 12 M12 16 V20 M8"
        + " 21 H16",
    "M3 21 Q3 14 9 14 Q15 14 15 21 M5 8 Q5 4 9 4 Q13 4 13 8 Q13 12 9 12 Q5 12 5 8 M16 4 Q22 8 16 12"
        + " M17 15 Q22 15 22 21",
    "M6 6 L18 18 M6 18 L18 6",
    "M3 5 H21 V19 H3 Z M6 10 H7 M11 10 H12 M16 10 H17 M8 15 H16",
    "M11 4 H4 V20 H11 M9 12 H22 M17 7 L22 12 L17 17",
    "M9 6 L15 12 L9 18",
    "M5 12 L10 17 L20 7",
    "M4 7 H20 V17 H4 Z M8 4 V7 M12 4 V7 M16 4 V7 M8 17 V20 M12 17 V20 M16 17 V20 M8 11 H16 V13 H8"
        + " Z",
    "M3 16 Q1 5 12 3 Q23 5 21 16 M5 18 H19 M12 14 L17 8",
    "M6 6 L19 12 L6 19 Z",
    "M4 9 Q6 3 12 3 Q19 3 21 10 M17 10 H21 V6 M20 15 Q18 21 12 21 Q5 21 3 14 M7 14 H3 V18",
    "M3 6 H21 V18 H3 Z M3 6 L12 13 L21 6",
    "M8 5 L12 3 L16 5 L21 7 V12 Q21 18 12 22 Q3 18 3 12 V7 Z M8 12 L11 15 L16 9",
    "M5 10 H19 V21 H5 Z M8 10 V7 A4 4 0 0 1 16 7 V10 M12 14 V17",
    "M15 6 L9 12 L15 18"
  };
  final Main m;
  final Art art = new Art(this), mini = new Art(this, 6);
  int page = HOME,
      row = 0,
      col = 0,
      tab = 0,
      hero = 0,
      rail = -1,
      choice = 0,
      genre = 0,
      sort = 0,
      offset = 0,
      photo = 0,
      scroll = 0;
  String search = "",
      status = "",
      code = "",
      uri = "",
      note = "",
      stage = "",
      estimate = "—",
      position = "—",
      panel = "";
  long start, anim;
  boolean animate = true;
  Game detail;
  Bitmap qr;
  List<Game> heroes = new ArrayList<>(), filtered = new ArrayList<>();
  List<String> genres = new ArrayList<>(), lines = new ArrayList<>();
  LinkedHashMap<String, List<Game>> feed = new LinkedHashMap<>(), sections = new LinkedHashMap<>();
  Canvas c;
  TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
  Typeface medium = Typeface.create("sans-serif-medium", 0),
      heavy = Typeface.create("sans-serif", Typeface.BOLD);
  RectF box = new RectF();
  Path path = new Path();
  Path[] glyphs = new Path[icons.length];

  Board(Main a) {
    super(a);
    m = a;
    setFocusable(true);
    setFocusableInTouchMode(true);
    for (int i = 0; i < icons.length; i++) glyphs[i] = glyph(i);
  }

  String t(String pt, String en) {
    return m.t(pt, en);
  }

  Path glyph(int id) {
    Path g = new Path();
    if (id == 3) {
      g.addCircle(10, 10, 7, Path.Direction.CW);
      g.moveTo(15, 15);
      g.lineTo(21, 21);
      return g;
    }
    if (id == 5) {
      g.addCircle(12, 7, 4, Path.Direction.CW);
      g.moveTo(4, 21);
      g.cubicTo(4, 11, 20, 11, 20, 21);
      return g;
    }
    String[] a = icons[id].replaceAll("([A-Z])", " $1 ").trim().split(" +");
    int j = 0, x = 0, y = 0;
    while (j < a.length) {
      String op = a[j++];
      switch (op) {
        case "M":
          g.moveTo(x = Integer.parseInt(a[j++]), y = Integer.parseInt(a[j++]));
          break;
        case "L":
          g.lineTo(x = Integer.parseInt(a[j++]), y = Integer.parseInt(a[j++]));
          break;
        case "H":
          g.lineTo(x = Integer.parseInt(a[j++]), y);
          break;
        case "V":
          g.lineTo(x, y = Integer.parseInt(a[j++]));
          break;
        case "Q":
          g.quadTo(
              Integer.parseInt(a[j++]),
              Integer.parseInt(a[j++]),
              x = Integer.parseInt(a[j++]),
              y = Integer.parseInt(a[j++]));
          break;
        case "Z":
          g.close();
          break;
      }
    }
    return g;
  }

  void change() {
    anim = SystemClock.uptimeMillis();
    invalidate();
  }

  void go(int screen) {
    page = screen;
    row = col = choice = scroll = 0;
    rail = -1;
    note = "";
    change();
  }

  void fill(int color) {
    p.setShader(null);
    p.setStyle(Paint.Style.FILL);
    p.setColor(color);
  }

  void rect(float x, float y, float w, float h, float radius, int color) {
    fill(color);
    c.drawRoundRect(x, y, x + w, y + h, radius, radius, p);
  }

  void outline(float x, float y, float w, float h, float r, int color, float stroke) {
    fill(color);
    p.setStrokeWidth(stroke);
    p.setStyle(Paint.Style.STROKE);
    c.drawRoundRect(x, y, x + w, y + h, r, r, p);
  }

  void font(float size, int color, int weight) {
    fill(color);
    p.setTextSize(size);
    p.setTypeface(weight == 2 ? heavy : weight == 1 ? medium : Typeface.DEFAULT);
    p.setLetterSpacing(weight == 2 ? -.018f : 0);
  }

  void text(String s, float x, float y, float size, int color, int weight, float max) {
    if (s == null) return;
    font(size, color, weight);
    s = s.replace('\n', ' ');
    if (p.measureText(s) > max && Languages.current.id > 2)
      p.setTextSize(Math.max(size * 0.83f, size * max / p.measureText(s)));
    if (p.measureText(s) > max) {
      int n = p.breakText(s, true, max - p.measureText("…"), null);
      s = s.substring(0, n) + "…";
    }
    c.save();
    c.clipRect(x - 2, y - size * 1.4f, x + max, y + size * .5f);
    c.drawText(s, x, y, p);
    c.restore();
  }

  void para(String s, int x, int y, int w, int size, int max, int color) {
    font(size, color, 0);
    StaticLayout l =
        StaticLayout.Builder.obtain(s, 0, s.length(), p, w)
            .setIncludePad(false)
            .setLineSpacing(3, 1)
            .setMaxLines(max)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build();
    c.save();
    c.translate(x, y);
    l.draw(c);
    c.restore();
  }

  void fade(float x, float y, float X, float Y, int... colors) {
    fill(WHITE);
    p.setShader(new LinearGradient(x, y, X, Y, colors, null, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, 1280, 720, p);
    p.setShader(null);
  }

  boolean pic(String u, float x, float y, float w, float h, float r, int size) {
    Bitmap b = (size <= 160 ? mini : art).get(u, size);
    if (b == null) return false;
    float k = Math.max(w / b.getWidth(), h / b.getHeight()),
        dx = (w - b.getWidth() * k) / 2,
        dy = (h - b.getHeight() * k) / 2;
    c.save();
    path.reset();
    box.set(x, y, x + w, y + h);
    path.addRoundRect(box, r, r, Path.Direction.CW);
    c.clipPath(path);
    box.set(x + dx, y + dy, x + w - dx, y + h - dy);
    fill(WHITE);
    c.drawBitmap(b, null, box, p);
    c.restore();
    return true;
  }

  void icon(int i, int x, int y, float size, int color) {
    c.save();
    c.translate(x, y);
    c.scale(size / 24, size / 24);
    fill(color);
    p.setStrokeWidth(1.9f);
    p.setStrokeJoin(Paint.Join.ROUND);
    p.setStrokeCap(Paint.Cap.ROUND);
    p.setStyle(Paint.Style.STROKE);
    c.drawPath(glyphs[i], p);
    c.restore();
  }

  void logo(int x, int y) {
    c.save();
    c.translate(x, y);
    fill(GREEN);
    path.reset();
    path.moveTo(0, 0);
    path.lineTo(10, 0);
    path.lineTo(32, 30);
    path.lineTo(22, 30);
    path.close();
    c.drawPath(path, p);
    path.reset();
    path.moveTo(22, 0);
    path.lineTo(32, 0);
    path.lineTo(10, 30);
    path.lineTo(0, 30);
    path.close();
    c.drawPath(path, p);
    fill(WHITE);
    path.reset();
    path.moveTo(29, 9);
    path.lineTo(40, 15);
    path.lineTo(29, 21);
    path.close();
    c.drawPath(path, p);
    c.restore();
  }

  void focus(float x, float y, float w, float h) {
    outline(x - 4, y - 4, w + 8, h + 8, 13, GREEN, 3);
  }

  void button(String label, float x, float y, float w, boolean on, boolean primary) {
    rect(x, y, w, 46, 10, on ? WHITE : primary ? GREEN : 0xe92b353a);
    if (on) focus(x, y, w, 46);
    text(label, x + 18, y + 30, 18, on || primary ? DARK : WHITE, 2, w - 30);
  }

  static final int[] RAIL = {0, 2, 6, 4, 5};
  static final int PAGE = 20, COLS = 5;

  String[] nav() {
    return new String[] {
      t("Início", "Home"),
      t("Catálogo", "Catalog"),
      t("Biblioteca", "Library"),
      t("Buscar", "Search"),
      t("Ajustes", "Settings"),
      m.account.saved() ? t("Perfil", "Profile") : t("Entrar", "Sign in"),
      t("Amigos", "Friends"),
      t("Bate-papo", "Chat")
    };
  }

  void top() {
    fade(0, 0, 0, 94, 0xdf05090c, 0x0005090c);
    logo(32, 23);
    text("XCG-Lounge TV", 82, 45, 18, WHITE, 2, 145);
    String[] labels = nav();
    for (int i = 0; i < 3; i++) {
      int x = 257 + i * 148;
      boolean focus = row == -1 && tab == i && rail < 0;
      if (i == page || focus) rect(x - 16, 17, 133, 42, 21, focus ? WHITE : 0x40252f34);
      text(labels[i], x, 45, 18, focus ? BG : i == page ? GREEN : WHITE, 1, 112);
    }
    rect(765, 17, 244, 42, 21, row == -1 && tab == 3 ? WHITE : 0xbb20292d);
    icon(3, 781, 27, 22, row == -1 && tab == 3 ? BG : WHITE);
    text(t("Buscar jogos", "Search games"), 816, 45, 17, row == -1 && tab == 3 ? BG : SOFT, 0, 182);
    boolean f = row == -1 && tab == 5 && rail < 0;
    rect(1028, 17, 216, 42, 21, f ? WHITE : 0xdd20292d);
    if (m.account.saved()) head(m.hub.player.image, 1034, 22, 32);
    else icon(5, 1039, 27, 22, f ? BG : WHITE);
    text(
        m.account.saved() && !m.hub.player.tag.isEmpty() ? m.hub.player.tag : labels[5],
        1077,
        45,
        17,
        f ? BG : WHITE,
        1,
        148);
  }

  void side() {
    if (rail >= 0) rect(0, 0, 1280, 720, 0, 0x89000000);
    int w = rail >= 0 ? 250 : 60;
    rect(19, 103, w, 364, 20, 0xf310171b);
    String[] labels = nav();
    for (int k = 0; k < RAIL.length; k++) {
      int i = RAIL[k];
      int y = 119 + 61 * k + (k >= 2 ? 14 : 0) + (k >= 3 ? 23 : 0);
      if (k == 2 || k == 3) rect(34, y - (k == 2 ? 15 : 20), w - 30, 1, 0, 0x26ffffff);
      boolean f = rail == i;
      if (f || page == i) rect(27, y, w - 16, 45, 13, f ? WHITE : 0xff213e35);
      if (i == 5 && !m.hub.player.image.isEmpty()) head(m.hub.player.image, 32, y + 5, 34);
      else icon(i == 6 ? 12 : i, 37, y + 10, 24, f ? BG : page == i ? GREEN : SOFT);
      if (rail >= 0) text(labels[i], 80, y + 30, 19, f ? BG : WHITE, 1, 164);
    }
  }

  void card(Game g, int x, int y, int w, int h, boolean on, boolean caption) {
    boolean wide = w > h + 20 && !g.wide.isEmpty();
    String url = g.pic(wide);
    rect(x, y, w, h, 9, GRAY);
    boolean ok = pic(url, x, y, w, h, 9, wide ? 480 : 320);
    if (!ok) para(g.title, x + 12, y + h / 2 - 19, w - 24, 17, 2, SOFT);
    if (on) focus(x, y, w, h);
    if (caption) {
      text(g.title, x, y + h + 24, 17, on ? GREEN : WHITE, 1, w);
      text(g.price.isEmpty() ? g.pub : g.price, x, y + h + 45, 15, SOFT, 0, w);
    }
  }

  void strip(String name, List<Game> list, int y, boolean on, boolean wide, boolean captions) {
    if (list == null || list.isEmpty() || !c.getClipBounds().intersects(80, y - 32, 1280, y + 224))
      return;
    int idx = on ? Math.min(col, list.size() - 1) : 0,
        step = wide ? 286 : 165,
        h = wide ? 151 : 151;
    int start = Math.max(0, Math.min(idx - (wide ? 2 : 4), list.size() - (wide ? 4 : 7)));
    text(name, 108, y, 23, WHITE, 2, 885);
    if (on) text((idx + 1) + "  /  " + list.size(), 1142, y, 16, SOFT, 1, 105);
    for (int i = start, x = 108; i < list.size() && x < 1280; i++, x += step)
      card(list.get(i), x, y + 20, step - 14, h, on && idx == i, captions);
  }

  void background(Game g) {
    if (g == null) return;
    String u = !g.hero.isEmpty() ? g.hero : !g.wide.isEmpty() ? g.wide : g.tile;
    pic(u, 232, -12, 1050, 590, 0, 1280);
    fade(227, 0, 1000, 0, BG, 0xce080d10, 0x65080d10, 0x02080d10);
    fade(0, 255, 0, 567, 0x00080d10, 0x83080d10, BG);
  }

  void home() {
    if (heroes.isEmpty()) {
      text(status, 110, 230, 24, WHITE, 1, 950);
      top();
      side();
      return;
    }
    Game g = heroes.get(hero % heroes.size());
    background(g);
    int shift = row <= 1 ? 0 : (row - 1) * 217;
    if (shift > 0) rect(0, 0, 1280, 720, 0, 0xc5080d10);
    c.save();
    c.clipRect(0, 78, 1280, 720);
    c.translate(0, -shift);
    if (shift < 340) {
      icon(6, 110, 116, 26, GREEN);
      text(
          t("DESTAQUES   /   XBOX CLOUD GAMING", "SPOTLIGHT   /   XBOX CLOUD GAMING"),
          146,
          136,
          15,
          GREEN,
          2,
          550);
      paraTitle(g.title, 109, 153, 660, 49);
      text(
          g.pub
              + "   •   "
              + String.join("  ·  ", g.genres.subList(0, Math.min(3, g.genres.size()))),
          110,
          288,
          18,
          WHITE,
          1,
          639);
      button(t("Ver detalhes   ›", "View details   ›"), 110, 316, 180, row == 0 && rail < 0, true);
      for (int i = 0; i < heroes.size(); i++)
        rect(322 + i * 27, 336, hero == i ? 21 : 9, 7, 4, hero == i ? GREEN : 0x86ffffff);
    }
    int index = 1;
    for (Map.Entry<String, List<Game>> e : feed.entrySet()) {
      boolean wide = index == 1 && e.getValue().get(0).wide.length() > 0;
      strip(
          e.getKey(), e.getValue(), 420 + (index - 1) * 217, row == index && rail < 0, wide, false);
      index++;
    }
    c.restore();
    top();
    side();
  }

  void paraTitle(String title, int x, int y, int width, int size) {
    font(size, WHITE, 2);
    if (p.measureText(title) > width * 1.75) font(size * .78f, WHITE, 2);
    StaticLayout l =
        StaticLayout.Builder.obtain(title, 0, title.length(), p, width)
            .setIncludePad(false)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build();
    c.save();
    c.translate(x, y);
    l.draw(c);
    c.restore();
  }

  int gridRows() {
    return (Math.min(PAGE, Math.max(0, filtered.size() - offset)) + COLS - 1) / COLS;
  }

  int gridCols(int r) {
    return Math.min(COLS, Math.max(0, filtered.size() - offset - (r - 1) * COLS));
  }

  boolean hasNext() {
    return offset + PAGE < filtered.size();
  }

  boolean hasPages() {
    return offset > 0 || hasNext();
  }

  int gridFirst() {
    return Math.max(0, Math.min(row - 2, gridRows() - 2));
  }

  void grid() {
    fade(0, 0, 950, 450, 0xff102923, BG);
    text(
        page == FAV ? t("Minha biblioteca", "My library") : t("Todos os jogos", "All games"),
        108,
        117,
        29,
        WHITE,
        2,
        675);
    endText(
        filtered.size()
            + t(" jogos     •     Página ", " games     •     Page ")
            + (offset / PAGE + 1)
            + " / "
            + Math.max(1, (filtered.size() + PAGE - 1) / PAGE),
        1239,
        116,
        17,
        SOFT,
        1,
        493);
    String[] labels = {
      page == FAV
          ? m.shelfNames()[m.shelf] + "  ⌄"
          : search.isEmpty() ? t("Buscar por nome", "Search by name") : search,
      genres.get(genre),
      sort == 0 ? t("Destaques", "Featured") : sort == 1 ? "A – Z" : "Z – A"
    };
    int[] xs = {108, 467, 794, 1032};
    for (int i = 0; i < 3; i++)
      button(
          labels[i], xs[i], 136, xs[i + 1] - xs[i] - 16, row == 0 && col == i && rail < 0, false);
    int start = gridFirst();
    for (int r = start; r < Math.min(start + 2, gridRows()); r++) {
      for (int j = 0; j < gridCols(r + 1); j++) {
        Game g = filtered.get(offset + r * COLS + j);
        int x = 108 + j * 229, y = 203 + (r - start) * 211;
        boolean active = row == r + 1 && col == j && rail < 0;
        rect(x, y, 211, 193, 12, 0xff181e23);
        if (!pic(g.tile, x, y, 211, 158, 11, 320)) icon(6, x + 85, y + 57, 40, SOFT);
        text(g.title, x + 10, y + 181, 16, active ? GREEN : WHITE, 1, 190);
        if (active) focus(x, y, 211, 193);
      }
    }
    if (gridRows() > 2) {
      rect(1250, 203, 4, 404, 2, 0x2bffffff);
      rect(1250, 203 + start * 404f / gridRows(), 4, 808f / gridRows(), 2, GREEN);
    }
    if (start + 2 >= gridRows() && hasPages()) {
      boolean f = row == gridRows() + 1 && rail < 0;
      if (offset > 0) button(t("‹  Anterior", "‹  Previous"), 790, 628, 194, f && col == 0, false);
      if (hasNext())
        button(t("Próxima página  ›", "Next page  ›"), 998, 628, 236, f && col == 1, true);
    } else if (hasPages())
      endText(t("↓   Mais jogos", "↓   More games"), 1234, 653, 17, GREEN, 1, 352);
    if (filtered.isEmpty())
      text(
          page == FAV
              ? m.fetching
                  ? t("Consultando sua conta…", "Checking your account…")
                  : t(
                      "Sem jogos para exibir. Use o primeiro botão para trocar de lista.",
                      "No games to display. Use the first button to change lists.")
              : t("Nenhum resultado", "No results"),
          110,
          290,
          21,
          SOFT,
          1,
          990);
    text(
        t("LB / RB   Trocar página", "LB / RB   Change page")
            + "     •     "
            + (page == FAV ? m.libraryInfo() : status),
        108,
        700,
        15,
        SOFT,
        0,
        1130);
    top();
    side();
  }

  List<Game> currentRow() {
    LinkedHashMap<String, List<Game>> r = page == HOME ? feed : sections;
    if (row < 1 || row > r.size()) return Collections.emptyList();
    return new ArrayList<>(r.values()).get(row - 1);
  }

  void details() {
    Game g = detail;
    background(g);
    int shift = row <= 1 ? 0 : 332 + (row - 2) * 260;
    if (shift > 0) rect(0, 0, 1280, 720, 0, 0xc1080d10);
    c.save();
    c.clipRect(0, 76, 1280, 720);
    c.translate(0, -shift);
    text(g.pub + (g.date.isEmpty() ? "" : "     /     " + g.date), 109, 110, 17, GREEN, 1, 760);
    paraTitle(g.title, 108, 127, 750, 44);
    text(
        String.join("   •   ", g.genres.subList(0, Math.min(4, g.genres.size()))),
        109,
        248,
        17,
        SOFT,
        1,
        765);
    para(g.desc.isEmpty() ? note : g.desc.replaceAll("\\s+", " "), 109, 268, 725, 18, 3, WHITE);
    String[] buttons = m.actions();
    int[] x = {108, 321, 559, 790, 988};
    for (int i = 0; i < buttons.length; i++)
      button(buttons[i], x[i], 357, x[i + 1] - x[i] - 15, row == 0 && col == i, i == 0);
    rect(937, 220, 288, 48, 10, 0xe40d1e1e);
    text(m.access(g), 953, 251, 19, GREEN, 2, 255);
    if (!g.age.isEmpty()) {
      rect(1027, 288, 198, 103, 12, 0xcb101419);
      text(g.age, 1046, 328, 23, WHITE, 2, 163);
      text(g.price, 1046, 367, 19, GREEN, 1, 160);
    }
    int i = 0;
    for (Map.Entry<String, List<Game>> e : sections.entrySet()) {
      strip(
          e.getKey(),
          e.getValue(),
          462 + i * 260,
          row == i + 1,
          !g.shots.isEmpty() && i == 0,
          true);
      i++;
    }
    c.restore();
    top();
  }

  void queue() {
    Game g = detail;
    pic(g.hero.isEmpty() ? g.pic(true) : g.hero, 0, 0, 1280, 720, 0, 1280);
    fade(0, 90, 0, 720, 0x13000000, 0x61050a0f, 0xff05090c);
    logo(52, 43);
    text(g.title, 62, 468, 37, WHITE, 2, 1148);
    text(stage, 63, 509, 22, WHITE, 1, 1150);
    String[] a = {
      t("POSIÇÃO", "POSITION"), t("TEMPO NA FILA", "ELAPSED"), t("ESTIMATIVA", "ESTIMATE")
    };
    String[] v = {position, Main.clock((SystemClock.elapsedRealtime() - start) / 1000), estimate};
    for (int i = 0; i < 3; i++) {
      text(a[i], 64 + i * 245, 566, 14, SOFT, 1, 225);
      text(v[i], 64 + i * 245, 603, 26, WHITE, 2, 205);
    }
    if (m.stream != null && !m.stream.session.serverName.isEmpty()) {
      text(t("SERVIDOR", "SERVER"), 799, 566, 14, SOFT, 1, 355);
      text(m.stream.session.serverName, 799, 603, 24, WHITE, 2, 410);
    }
    rect(64, 639, 1150, 6, 4, 0x47ffffff);
    rect(
        64 + (animate ? Math.abs((SystemClock.uptimeMillis() / 4) % 2020 - 1010) : 0),
        639,
        140,
        6,
        4,
        GREEN);
    text(t("Voltar   •   Abrir guia", "Back   •   Open guide"), 64, 681, 16, SOFT, 1, 680);
    postInvalidateDelayed(animate ? 32 : 1000);
  }

  void login() {
    if (!heroes.isEmpty()) background(heroes.get(hero % heroes.size()));
    rect(0, 0, 1280, 720, 0, 0xb5050d10);
    logo(72, 66);
    text("XCG-Lounge TV", 124, 91, 22, WHITE, 2, 311);
    text(t("Jogue na sua TV", "Play on your TV"), 74, 222, 49, WHITE, 2, 670);
    para(
        t(
            "Entre com a conta Microsoft vinculada ao Xbox. Leia o QR no celular e confirme o"
                + " código desta TV.",
            "Sign in with the Microsoft account linked to Xbox. Scan the QR on your phone and"
                + " confirm this TV’s code."),
        76,
        253,
        576,
        22,
        4,
        SOFT);
    button(t("Entrar com QR Code", "Sign in with QR code"), 76, 394, 262, choice == 0, true);
    button(t("Explorar catálogo", "Browse games"), 358, 394, 218, choice == 1, false);
    para(note, 76, 470, 576, 18, 4, GREEN);
    para(
        t(
            "Cliente independente baseado no XStreaming. Confira a solicitação da Microsoft antes"
                + " de autorizar. Nunca compartilhe o código.",
            "Independent XStreaming-based client. Check Microsoft’s prompt before authorizing."
                + " Never share this code."),
        76,
        594,
        609,
        16,
        3,
        SOFT);
    rect(764, 114, 424, 504, 27, 0xf1192327);
    if (qr != null) {
      fill(WHITE);
      p.setFilterBitmap(false);
      c.drawBitmap(qr, null, new Rect(836, 154, 1116, 434), p);
      p.setFilterBitmap(true);
      text(code, 835, 498, 39, WHITE, 2, 321);
      text(uri, 794, 550, 18, SOFT, 1, 370);
    } else {
      icon(5, 920, 235, 108, GREEN);
      para(
          t(
              "Selecione Entrar para gerar um código de uso único.",
              "Select Sign in to generate a one-time code."),
          819,
          397,
          304,
          22,
          4,
          WHITE);
    }
  }

  void menu() {
    if (page == SET) settingsView();
    else if (page == SOCIAL && m.socialMode == 0 && m.stream == null) profileView();
    else if (m.socialActive() && m.community.full()) new SocialView(m.community).full();
    else guideView();
  }

  void mid(String s, int x, int y, float size, int color, int weight, int max) {
    font(size, color, weight);
    text(s, x - Math.min(max, p.measureText(s)) / 2, y, size, color, weight, max);
  }

  void endText(String s, int right, int y, int size, int color, int weight, int max) {
    font(size, color, weight);
    text(s, right - Math.min(max, p.measureText(s)), y, size, color, weight, max);
  }

  void head(String u, int x, int y, int size) {
    rect(x, y, size, size, size / 2, 0xff2a4141);
    if (!pic(u, x, y, size, size, size / 2, 160)) {
      String tag = m.hub.player.tag.trim();
      if (tag.isEmpty() || !Objects.equals(u, m.hub.player.image))
        icon(5, x + size / 5, y + size / 5, size * .6f, GREEN);
      else
        mid(
            tag.substring(0, tag.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
            x + size / 2,
            y + size * 2 / 3,
            size * .48f,
            GREEN,
            2,
            size);
    }
    outline(x, y, size, size, size / 2, 0x30ffffff, 1);
  }

  void points(int x, int y, int size, int color, int fg) {
    rect(x, y, size, size, size / 2, color);
    mid("G", x + size / 2, y + size * 3 / 4, size * .69f, fg, 2, size);
  }

  void settingsView() {
    Hub h = m.hub;
    PlayerCard user = h.player;
    fade(0, 0, 1180, 730, 0xff182328, 0xff14191e, 0xff101417);
    rect(0, 0, 335, 720, 0, 0xff101417);
    rect(334, 0, 1, 720, 0, 0x12ffffff);
    head(user.image, 38, 40, 48);
    text(user.tag.isEmpty() ? t("Meu perfil", "Profile") : user.tag, 101, 60, 19, WHITE, 2, 205);
    text(m.account.saved() ? "Xbox" : t("Visitante", "Guest"), 101, 82, 15, SOFT, 0, 205);
    rect(36, 118, 266, 1, 0, 0x20ffffff);
    String[] cats = h.categories();
    int[] catIcons = {6, 9, 5, 4};
    for (int i = 0; i < 4; i++) {
      int y = 156 + 68 * i;
      boolean active = h.group == i, f = active && h.sidebar;
      if (active) {
        rect(25, y, 285, 55, 11, f ? WHITE : 0xff213933);
        if (!f) rect(25, y + 12, 4, 31, 2, GREEN);
      }
      int color = f ? DARK : active ? GREEN : SOFT;
      icon(catIcons[i], 45, y + 15, 24, color);
      text(cats[i], 84, y + 35, 19, color, active ? 2 : 1, 217);
    }
    logo(42, 629);
    text("XCG-Lounge TV", 94, 652, 17, WHITE, 2, 142);
    text("0.6.0", 245, 653, 15, SOFT, 1, 63);
    text(t("CONFIGURAÇÕES", "SETTINGS"), 388, 59, 15, GREEN, 2, 472);
    text(cats[h.group], 386, 107, 37, WHITE, 2, 618);
    icon(13, 1198, 49, 27, SOFT);
    int[][] ids = {
      {6, 18, 10, 19, 8, 4}, {9, 21, 19}, {20, 5, 14, 1, 5, 23, 2, 2, 12, 7, 15}, {4, 20}
    };
    int first = Math.max(0, Math.min(choice - 4, lines.size() - 6));
    if (lines.size() > 6)
      endText((choice + 1) + "  /  " + lines.size(), 1174, 99, 17, SOFT, 1, 150);
    for (int i = first; i < Math.min(first + 6, lines.size()); i++) {
      int y = 145 + (i - first) * 69;
      boolean f = !h.sidebar && choice == i;
      int fg = f ? WHITE : 0xffedf1f3;
      rect(388, y, 844, 61, 11, f ? 0xff107846 : 0xff242a30);
      if (f) outline(388, y, 844, 61, 11, GREEN, 2);
      String[] parts = lines.get(i).split("\t", 2);
      icon(
          h.group == 2 && !m.account.saved() ? 5 : ids[h.group][i],
          410,
          y + 19,
          23,
          f ? WHITE : SOFT);
      text(parts[0], 453, y + 38, 20, fg, 1, h.group == 2 ? 690 : 370);
      if (parts.length == 2) endText(parts[1], 1164, y + 38, 19, f ? WHITE : GREEN, 1, 338);
      icon(16, 1181, y + 19, 23, f ? WHITE : SOFT);
    }
    rect(388, 577, 844, 1, 0, 0x20ffffff);
    para(h.help(), 389, 597, 828, 18, 2, SOFT);
    text(
        t(
            "←   Seções       OK   Selecionar       Voltar   Fechar",
            "←   Sections       OK   Select       Back   Close"),
        389,
        681,
        16,
        WHITE,
        1,
        839);
    if (h.picking) servers();
  }

  void servers() {
    Hub h = m.hub;
    rect(0, 0, 1280, 720, 0, 0xb9070c0d);
    rect(570, 24, 682, 672, 19, 0xff171e23);
    outline(570, 24, 682, 672, 19, 0x31ffffff, 1);
    text(t("Servidor", "Server"), 609, 87, 33, WHITE, 2, 462);
    text(t("Disponível para a próxima partida", "For your next game"), 610, 122, 17, SOFT, 0, 590);
    int n = h.regions == null ? 1 : h.regions.all.size() + 1;
    int first = Math.max(0, Math.min(h.serverIndex - 3, n - 8));
    for (int i = first; i < Math.min(first + 8, n); i++) {
      int y = 147 + 58 * (i - first);
      Regions.Site site = i == 0 ? null : h.regions.all.get(i - 1);
      boolean f = i == h.serverIndex, sel = h.selected().equals(i == 0 ? "" : site.id);
      rect(596, y, 627, 51, 10, f ? 0xff107846 : 0xff242c31);
      if (f) outline(596, y, 627, 51, 10, GREEN, 2);
      icon(i == 0 ? 21 : 9, 615, y + 15, 22, f ? WHITE : SOFT);
      text(i == 0 ? h.automatic() : site.name, 655, y + 33, 19, WHITE, 1, 365);
      if (i != 0 && site.primary) text(t("Padrão", "Default"), 1054, y + 33, 15, WHITE, 1, 108);
      if (sel) icon(17, 1172, y + 12, 26, f ? WHITE : GREEN);
    }
    endText((h.serverIndex + 1) + " / " + n, 1209, 83, 16, SOFT, 1, 104);
    para(
        h.regionNote.isEmpty()
            ? t(
                "OK para salvar. Voltar mantém a seleção atual.",
                "OK to save. Back keeps your current choice.")
            : h.regionNote,
        607,
        625,
        590,
        17,
        2,
        SOFT);
  }

  void guideView() {
    Hub h = m.hub;
    PlayerCard user = h.player;
    boolean game = page == GUIDE, profile = !game && m.socialMode == 0;
    int x = 45, w = 382;
    if (m.socialActive() && m.stream == null) {
      if (!heroes.isEmpty()) background(heroes.get(Math.floorMod(hero, heroes.size())));
      else fade(0, 0, 1280, 720, 0xff152322, BG, 0xff192527);
    }
    rect(0, 0, 1280, 720, 0, 0x74020406);
    fade(0, 0, 680, 0, 0x9a06090b, 0x0005090c);
    int[] ico = {6, 12, 7, 5, 13};
    for (int i = 0; i < 5; i++) {
      int tx = x + 6 + i * 82;
      boolean f = h.tabs && col == i, active = h.guideTab == i;
      if (f || active) rect(tx, 17, 43, 41, 11, f ? WHITE : 0xff32413e);
      if (i == 3 && !user.image.isEmpty()) head(user.image, tx + 7, 23, 29);
      else if (i == 0) {
        c.save();
        c.translate(tx + 8, 27);
        c.scale(.71f, .71f);
        logo(0, 0);
        c.restore();
      } else icon(ico[i], tx + 9, 25, 25, f ? BG : active ? GREEN : WHITE);
      if (active) rect(tx + 11, 57, 21, 3, 2, GREEN);
    }
    rect(x, 74, w, 620, 18, 0xf912161a);
    outline(x, 74, w, 620, 18, 0x23ffffff, 1);
    if (m.socialActive()) {
      new SocialView(m.community).panel();
      return;
    }
    int start = 0, y = 145, visible = 8;
    if (game || profile) {
      c.save();
      path.reset();
      box.set(x, 74, x + w, 303);
      path.addRoundRect(box, 18, 18, Path.Direction.CW);
      c.clipPath(path);
      if (game) {
        pic(detail.hero.isEmpty() ? detail.tile : detail.hero, x, 74, w, 210, 0, 160);
        fade(0, 74, 0, 259, 0x6612161a, 0xc512161a, 0xff12161a);
      } else fade(x, 74, x + w, 285, 0xff514236, 0xff25302e, 0xff12161a);
      c.restore();
      if (game) {
        rect(x + 152, 94, 78, 78, 11, GRAY);
        if (!pic(detail.tile, x + 152, 94, 78, 78, 11, 160)) icon(6, x + 172, 114, 38, GREEN);
        mid(
            m.started ? t("Jogando agora", "Now playing") : t("Na fila", "In queue"),
            x + 191,
            197,
            15,
            SOFT,
            1,
            348);
        mid(detail.title, x + 191, 225, 21, WHITE, 2, 340);
        PlayerCard.Progress a = user.progress(detail);
        rect(x + 20, 243, 342, 54, 10, 0xff20262b);
        if (a != null) {
          points(x + 34, 256, 17, WHITE, BG);
          text(a.score(), x + 58, 270, 15, WHITE, 1, 110);
          icon(11, x + 172, 255, 17, WHITE);
          text(a.counts(), x + 196, 270, 15, WHITE, 1, 82);
          if (a.percent >= 0) {
            endText(a.percent + "%", x + 346, 270, 15, GREEN, 1, 66);
            rect(x + 34, 281, 312, 4, 2, 0xff465157);
            rect(x + 34, 281, 312 * a.percent / 100, 4, 2, GREEN);
          }
        } else {
          icon(9, x + 33, 260, 19, GREEN);
          String place = m.stream == null ? "" : m.stream.session.serverName;
          text(place.isEmpty() ? h.serverName() : place, x + 62, 276, 16, WHITE, 1, 157);
          endText(
              m.stream == null
                  ? ""
                  : m.stream.session.height + "p  ·  " + m.stream.session.fps + " fps",
              x + 346,
              276,
              15,
              SOFT,
              1,
              125);
        }
        y = 311;
        visible = 7;
      } else {
        head(user.image, x + 150, 100, 82);
        mid(user.tag.isEmpty() ? panel : user.tag, x + 191, 216, 24, WHITE, 2, 330);
        points(x + 146, 232, 19, WHITE, BG);
        text(user.score.isEmpty() ? "—" : user.score, x + 174, 248, 17, WHITE, 1, 154);
        if (!user.presence.isEmpty()) mid(user.presence, x + 191, 277, 16, GREEN, 1, 316);
        y = 307;
        visible = 6;
      }
    } else {
      text(panel, x + 22, 123, 25, WHITE, 2, 337);
      y = 148;
      visible = 9;
    }
    int step = game ? 46 : profile ? 54 : 55;
    start = Math.max(0, Math.min(choice - visible + 2, lines.size() - visible));
    int[] actions = {20, 14, 8, 6, 12, 5, 7, 11, 21, 4, 15};
    int[] profileActions = {16, 12, 7, 11, 4, 15};
    for (int i = start; i < Math.min(lines.size(), start + visible); i++, y += step) {
      boolean f = choice == i && !h.tabs;
      int color = f ? DARK : WHITE;
      String[] parts = lines.get(i).split("\t", 2);
      if (f) rect(x + 14, y, w - 28, step - 4, 9, WHITE);
      boolean person = !game && (m.socialMode == 1 || m.socialMode == 3) && i > 0;
      int cy = y + (step - 4) / 2;
      if (person) head(h.avatars.get(i), x + 24, cy - 18, 36);
      else if (game || profile || i == 0) {
        int iconId = game ? actions[i] : profile ? profileActions[i] : 16;
        if (!game && i == 0) {
          c.save();
          c.rotate(180, x + 38, cy);
          icon(iconId, x + 28, cy - 10, 20, color);
          c.restore();
        } else icon(iconId, x + 28, cy - 10, 20, f ? DARK : iconId == 15 ? 0xffff8282 : SOFT);
      } else icon(m.socialMode == 2 ? 11 : 7, x + 28, cy - 10, 20, color);
      int tx = x + (person ? 72 : 62);
      text(
          parts[0],
          tx,
          cy + (person ? 0 : 6),
          person ? 16 : 17,
          color,
          1,
          game && i == 2 ? 218 : 277);
      if (person && parts.length > 1) text(parts[1], tx, cy + 18, 14, f ? DARK : SOFT, 0, 270);
      if (game && i == 2) {
        boolean on = m.stream != null && m.stream.statsOn;
        rect(x + 308, cy - 10, 39, 21, 11, on ? 0xff16965a : 0xff59646a);
        rect(x + (on ? 328 : 311), cy - 7, 15, 15, 8, WHITE);
      }
      if (game && (i == 3 || i == 8) && !f) rect(x + 26, y + step - 1, w - 52, 1, 0, 0x20ffffff);
    }
    rect(x + 24, 645, w - 48, 1, 0, 0x21ffffff);
    if (note.isEmpty()) {
      text(
          t("LB  /  RB     Trocar aba", "LB  /  RB     Switch tab"), x + 27, 674, 14, SOFT, 1, 220);
      endText((choice + 1) + " / " + lines.size(), x + w - 28, 674, 14, SOFT, 1, 85);
    } else text(note, x + 26, 674, 14, SOFT, 1, w - 48);
  }

  void profileView() {
    Hub h = m.hub;
    PlayerCard user = h.player;
    List<Game> games = m.recent();
    int r = h.profileRow, k = h.profileCol;
    boolean lower = r >= 2;
    if (!lower) {
      fade(52, 12, 1180, 201, 0xff141b20, 0xff553c30, 0xff98674a, 0xff322522);
      fade(0, 64, 0, 409, 0x03091014, 0x78091014, BG);
      head(user.image, 65, 74, 122);
      text(user.tag.isEmpty() ? t("Meu perfil", "Profile") : user.tag, 212, 125, 48, WHITE, 2, 788);
      points(214, 147, 22, WHITE, BG);
      text(user.score.isEmpty() ? "—" : user.score, 246, 166, 19, WHITE, 2, 142);
      if (!user.name.equals(user.tag)) text(user.name, 391, 166, 18, WHITE, 1, 449);
      if (!m.lounge.status.isEmpty()) text(m.lounge.status, 214, 197, 17, GREEN, 1, 333);
      text(t("PERFIL XBOX", "XBOX PROFILE"), 1042, 99, 16, WHITE, 2, 180);
      String[] actions = {
        m.lounge.statusText(),
        t("Amigos", "Friends"),
        t("Bate-papo", "Chat"),
        t("Ajustes", "Settings"),
        t("Atualizar", "Refresh")
      };
      int[] symbols = {5, 12, 7, 4, 21};
      for (int i = 0; i < 5; i++) {
        boolean focus = r == 0 && k == i;
        int x = i == 0 ? 67 : 92 + i * 173, color = focus ? BG : WHITE;
        rect(x, 228, i == 0 ? 186 : 161, 46, 12, focus ? WHITE : 0xdd242a2f);
        if (i == 0 && !m.lounge.status.isEmpty()) {
          rect(x + 14, 241, 20, 20, 10, m.lounge.status.equals("Online") ? 0xff14995b : 0xff596266);
          icon(m.lounge.status.equals("Online") ? 17 : 13, x + 16, 243, 16, WHITE);
        } else icon(symbols[i], x + 16, 240, 22, color);
        text(actions[i], x + 46, 258, 17, color, 1, i == 0 ? 120 : 110);
        if (i == 0) icon(16, x + 158, 241, 19, color);
      }
      endText(note, 1218, 257, 15, SOFT, 1, 251);
      text(t("Jogados recentemente", "Recently played"), 67, 335, 23, WHITE, 2, 730);
      int start = r == 1 ? Math.max(0, Math.min(k - 3, games.size() - 7)) : 0;
      if (games.isEmpty())
        text(
            t("Nenhuma partida recente disponível.", "No recent games available."),
            68,
            396,
            19,
            SOFT,
            0,
            860);
      for (int i = start, x = 68; i < games.size() && x < 1278; i++, x += 166) {
        Game game = games.get(i);
        rect(x, 358, 152, 191, 10, 0xff192126);
        card(game, x, 358, 152, 152, r == 1 && i == k, false);
        text(game.title, x + 9, 536, 15, WHITE, 1, 134);
      }
      if (!games.isEmpty())
        endText((r == 1 ? k + 1 : 1) + " / " + games.size(), 1213, 334, 16, SOFT, 1, 120);
    }
    int top = lower ? 65 : 605;
    text(t("Conquistas", "Achievements"), 67, top, 26, WHITE, 2, 451);
    if (lower) endText(t("↑  Voltar ao perfil", "↑  Back to profile"), 1214, top, 17, SOFT, 1, 400);
    points(69, top + 27, 27, GREEN, DARK);
    text(
        (user.score.isEmpty() ? "—" : user.score) + "   Gamerscore",
        108,
        top + 48,
        19,
        WHITE,
        1,
        348);
    icon(11, 464, top + 26, 27, GREEN);
    text(t("Progresso por jogo", "Progress by game"), 506, top + 48, 19, WHITE, 1, 350);
    if (user.titles.isEmpty()) {
      endText(
          t("Sem dados de conquistas", "No achievement data"), 1214, top + 48, 17, SOFT, 1, 390);
      return;
    }
    endText(
        user.titles.size() == 1
            ? t("1 título", "1 title")
            : user.titles.size() + t(" títulos", " titles"),
        1214,
        top + 48,
        17,
        SOFT,
        1,
        295);
    if (!lower) {
      rect(69, 678, 1148, 1, 0, 0x20ffffff);
      return;
    }
    int first = lower ? Math.max(0, (r - 2) - 4) * 3 : 0;
    for (int i = first; i < user.titles.size() && i < first + 15; i++) {
      int x = 68 + (i % 3) * 388, y = top + 82 + (i - first) / 3 * 106;
      PlayerCard.Progress a = user.titles.get(i);
      boolean selected = lower && (r - 2) * 3 + k == i;
      rect(x, y, 373, 92, 11, selected ? 0xff213d35 : 0xff1c2228);
      if (selected) focus(x, y, 373, 92);
      if (!pic(a.image, x + 9, y + 9, 74, 74, 7, 160)) icon(11, x + 31, y + 28, 32, SOFT);
      text(a.title, x + 96, y + 28, 17, WHITE, 2, 260);
      points(x + 97, y + 44, 15, SOFT, BG);
      text(a.score(), x + 118, y + 57, 14, SOFT, 1, 100);
      icon(11, x + 222, y + 44, 15, SOFT);
      text(a.counts(), x + 242, y + 57, 14, SOFT, 1, 71);
      if (a.percent >= 0) {
        endText(a.percent + "%", x + 357, y + 57, 14, WHITE, 1, 46);
        rect(x + 97, y + 72, 259, 4, 2, 0xff3d4a50);
        rect(x + 97, y + 72, 259 * a.percent / 100, 4, 2, GREEN);
      }
    }
  }

  void about() {
    background(detail);
    rect(0, 0, 1280, 720, 0, 0xcf080d10);
    text(detail.title, 70, 77, 32, WHITE, 2, 1141);
    c.save();
    c.clipRect(70, 106, 1210, 658);
    int y = 116 - scroll;
    text(
        detail.pub + "    •    " + detail.date + "   " + detail.age,
        70,
        y + 19,
        18,
        GREEN,
        1,
        1110);
    String body =
        detail.desc
            + "\n\n"
            + String.join("   •   ", detail.genres)
            + "\n\n"
            + detail.extras
            + "\n\n"
            + (detail.plans.isEmpty() ? "" : "Game Pass  • " + detail.plans);
    para(body, 70, y + 48, 1095, 21, 250, WHITE);
    c.restore();
    text(
        t("↑ ↓   Rolar     •     Voltar", "↑ ↓   Scroll     •     Back"),
        70,
        694,
        16,
        SOFT,
        1,
        650);
  }

  protected void onDraw(Canvas canvas) {
    super.onDraw(canvas);
    c = canvas;
    c.save();
    float scale = Math.min(getWidth() / 1280f, getHeight() / 720f);
    c.translate((getWidth() - 1280 * scale) / 2, (getHeight() - 720 * scale) / 2);
    c.scale(scale, scale);
    c.clipRect(0, 0, 1280, 720);
    if (page != GUIDE && page != PLAY && !(page == SOCIAL && m.stream != null)) c.drawColor(BG);
    long dt = SystemClock.uptimeMillis() - anim;
    if (animate && dt < 110 && page != PLAY && page != QUEUE) {
      c.translate(0, 5 * (1 - dt / 110f));
      postInvalidateOnAnimation();
    }
    switch (page) {
      case HOME:
        home();
        break;
      case GRID:
      case FAV:
        grid();
        break;
      case DETAIL:
        details();
        break;
      case LOGIN:
        login();
        break;
      case QUEUE:
        queue();
        break;
      case PHOTO:
        pic(detail.shots.get(photo), 0, 0, 1280, 720, 0, 1920);
        text((photo + 1) + " / " + detail.shots.size(), 63, 671, 20, WHITE, 2, 170);
        break;
      case ABOUT:
        about();
        break;
      case SHOP:
        background(detail);
        rect(0, 0, 1280, 720, 0, 0xb0070b0e);
        text(detail.title, 91, 211, 35, WHITE, 2, 620);
        para(
            t(
                "Leia o QR para conferir a oferta e finalizar a compra na loja oficial pelo"
                    + " celular.",
                "Scan to review the offer and complete the purchase on your phone."),
            92,
            251,
            560,
            23,
            5,
            WHITE);
        text(detail.price, 92, 414, 28, GREEN, 2, 499);
        if (qr != null) {
          fill(WHITE);
          c.drawBitmap(qr, 798, 196, p);
        }
        break;
      case PLAY:
        break;
      default:
        menu();
    }
    if (m.lounge != null && m.lounge.open()) m.lounge.draw();
    c.restore();
  }
}
