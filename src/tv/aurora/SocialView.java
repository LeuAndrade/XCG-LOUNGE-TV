package tv.aurora;

import static tv.aurora.Board.*;
import static tv.aurora.SocialData.*;

import java.util.*;

final class SocialView {
  final Board b;
  final Community s;
  final Main m;
  final boolean en;
  final int panel = 0xff1e2329, muted = 0xffaeb7be;

  SocialView(Community state) {
    s = state;
    b = s.b;
    m = s.m;
    en = m.en;
  }

  String t(String pt, String eng) {
    return m.t(pt, eng);
  }

  boolean on(int i) {
    return !s.friendTabs && s.index == 0 && s.col == i && !m.hub.tabs;
  }

  void chip(int x, int y, int w, String title, int id, int symbol) {
    boolean f = on(id);
    int color = f ? BG : WHITE;
    b.rect(x, y, w, 40, 11, f ? WHITE : 0xff282e34);
    if (symbol >= 0) b.icon(symbol, x + 10, y + 10, 20, color);
    if (!title.isEmpty())
      b.text(title, x + (symbol >= 0 ? 38 : 15), y + 26, 16, color, 1, w - (symbol >= 0 ? 48 : 26));
  }

  String note(String empty) {
    return s.loading ? t("Carregando…", "Loading…") : s.error.isEmpty() ? empty : s.error;
  }

  void avatar(Person u, int x, int y, int w) {
    b.rect(x, y, w, w, w / 2, 0xff29443f);
    if (!b.pic(u.photo, x, y, w, w, w / 2, 160)) {
      String name = u.label().trim();
      if (name.isEmpty() || name.equals(u.id)) b.icon(5, x + w / 5, y + w / 5, w * .6f, GREEN);
      else
        b.mid(
            name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
            x + w / 2,
            y + 2 * w / 3,
            w * .48f,
            GREEN,
            2,
            w);
    }
    if (!u.state.isEmpty()) {
      int d = w / 4 + 2, cx = x + w - d, cy = y + w - d;
      b.rect(cx - 2, cy - 2, d + 4, d + 4, d, BG);
      b.rect(cx, cy, d, d, d, u.online ? 0xff39dc8a : 0xff697480);
      b.icon(u.online ? 17 : 13, cx + 1, cy + 1, d - 2, WHITE);
    }
  }

  void panel() {
    if (s.mode == 4) thread();
    else if (s.mode == 2) compact();
    else list();
  }

  void tabs() {
    for (int i = 0; i < 2; i++) {
      int x = i == 0 ? 64 : 172, w = i == 0 ? 100 : 235;
      boolean selected = s.requests == (i == 1), f = selected && s.friendTabs && !m.hub.tabs;
      if (selected) b.rect(x, 193, w, 43, 9, f ? 0xff30413c : 0xff282d33);
      if (f) b.outline(x, 193, w, 43, 9, GREEN, 2);
      if (selected) b.rect(x + 6, 232, w - 12, 4, 2, WHITE);
      b.mid(
          i == 0 ? t("Tudo", "All") : t("Solicitações", "Requests"),
          x + w / 2 - (i == 1 && s.pending() > 0 ? 17 : 0),
          220,
          16,
          selected ? WHITE : muted,
          1,
          w - (i == 1 ? 58 : 10));
      if (i == 1 && s.pending() > 0) {
        b.rect(364, 202, 34, 23, 6, 0xff087849);
        b.mid("" + s.pending(), 381, 219, 14, WHITE, 2, 31);
      }
    }
  }

  void requestList() {
    FriendRequests data = s.invitations;
    if (data.items.isEmpty()) {
      b.mid(note(t("Nenhuma solicitação", "No requests")), 236, 354, 16, SOFT, 1, 326);
      return;
    }
    String[] labels = {
      t("Recebidas", "Received"),
      t("Enviadas", "Sent"),
      t("Sugestões de amigos", "Friend suggestions"),
      t("Jogou recentemente com", "Recently played with")
    };
    int start = Math.max(0, Math.min(s.index - 6, data.items.size() - 7));
    int y = 249;
    for (int i = start; i < Math.min(start + 7, data.items.size()); i++, y += 59) {
      FriendRequests.Item item = data.items.get(i);
      Person p = item.person;
      int g = item.group;
      boolean f = s.index == i + 1 && !m.hub.tabs;
      if (f) {
        b.rect(61, y, 349, 55, 10, 0xff233934);
        if (s.col == 0) b.outline(61, y, 349, 55, 10, GREEN, 2);
      }
      if (p == null) {
        String count =
            data.invalid[g] ? "  •  !" : g < 2 ? "  (" + data.lists.get(g).size() + ")" : "";
        if (g == 3 && !f) b.rect(63, y + 4, 345, 47, 9, 0xff22282e);
        else if (!f && i > start) b.rect(73, y + 1, 326, 1, 0, 0xff34393f);
        b.text(labels[g] + count, 75, y + 34, 16, WHITE, 2, 288);
        if (data.invalid[g]) b.icon(21, 370, y + 17, 20, SOFT);
        else {
          b.c.save();
          b.c.rotate(data.folded[g] ? 90 : -90, 380, y + 28);
          b.icon(16, 370, y + 18, 20, SOFT);
          b.c.restore();
        }
      } else {
        avatar(p, 70, y + 8, 39);
        b.text(p.label(), 120, y + 23, 16, WHITE, 2, item.max() == 2 ? 180 : 224);
        b.text(
            g == 2
                ? t("Sugestão para você", "Suggested for you")
                : p.name.isEmpty() ? p.status(en) : p.name,
            120,
            y + 43,
            14,
            SOFT,
            0,
            item.max() == 2 ? 176 : 216);
        for (int j = 1; j <= item.max(); j++) {
          int x = 362 - (item.max() - j) * 49;
          boolean active = f && s.col == j;
          boolean cross = g == 1 || j == 2;
          if (active) b.rect(x - 4, y + 8, 38, 38, 11, cross ? 0xffb33147 : 0xff07844e);
          if (cross || g == 0) b.icon(cross ? 13 : 17, x + 3, y + 15, 24, WHITE);
          else {
            b.icon(5, x, y + 16, 21, WHITE);
            b.mid("+", x + 24, y + 35, 18, WHITE, 1, 13);
          }
        }
        if (f && m.stream == null) {
          avatar(p, 776, 209, 118);
          b.mid(p.label(), 835, 388, 36, WHITE, 2, 672);
          b.mid(p.name.isEmpty() ? p.status(en) : p.name, 835, 424, 18, SOFT, 1, 675);
          b.mid(s.requestAction(item, s.col), 835, 482, 21, GREEN, 2, 687);
        }
      }
    }
    String hint = "";
    if (s.index > 0 && s.index <= data.items.size()) {
      FriendRequests.Item item = data.items.get(s.index - 1);
      hint =
          item.person == null
              ? (data.invalid[item.group]
                  ? t("Tentar novamente", "Try again")
                  : data.folded[item.group] ? t("Expandir", "Expand") : t("Recolher", "Collapse"))
              : s.requestAction(item, s.col);
    }
    if (s.index > 0 && s.index <= data.items.size()) {
      FriendRequests.Item item = data.items.get(s.index - 1);
      int group = item.group;
      if (item.person == null
          && !data.invalid[group]
          && !data.folded[group]
          && data.lists.get(group).isEmpty()) {
        hint =
            group == 3
                ? t("Nenhum jogador recente", "No recent players")
                : group == 2
                    ? t("Sem sugestões", "No suggestions")
                    : t("Sem solicitações", "No requests");
      }
    }
    b.mid(s.sending ? t("Aguarde…", "Please wait…") : note(hint), 235, 685, 14, GREEN, 1, 331);
  }

  void list() {
    boolean friends = s.mode == 1;
    String title =
        s.compose
            ? t("Novo chat", "New chat")
            : friends ? t("Amigos", "Friends") : t("Bate-papo", "Chat");
    b.icon(friends ? 12 : 7, 68, 99, 25, GREEN);
    b.text(title, 105, 120, 25, WHITE, 2, 245);
    if (!s.requests && !s.rows.isEmpty())
      b.endText((s.index == 0 ? "" : s.index + " / ") + s.rows.size(), 402, 118, 14, SOFT, 1, 95);
    chip(
        64,
        141,
        294,
        friends
            ? s.requests || s.query.isEmpty()
                ? t("Pesquisar ou adicionar amigos", "Find or add friends")
                : s.query
            : t("Novo chat", "New chat"),
        0,
        friends ? 3 : 7);
    chip(367, 141, 40, "", 1, 21);
    if (s.sections()) tabs();
    if (s.requests) {
      requestList();
      return;
    }
    if (s.rows.isEmpty()) {
      b.mid(
          note(
              friends
                  ? t("Nenhum jogador encontrado", "No players found")
                  : t("Nenhuma conversa", "No conversations")),
          236,
          347,
          17,
          SOFT,
          1,
          342);
      return;
    }
    int visible = s.sections() ? 5 : 6;
    int start = Math.max(0, Math.min(s.index - visible + 1, s.rows.size() - visible)),
        y = s.sections() ? 249 : 201;
    for (int i = start; i < Math.min(start + visible, s.rows.size()); i++) {
      Row r = s.rows.get(i);
      Person u = r.person;
      boolean inbox = !friends || i < s.unread, focus = s.index == i + 1 && !m.hub.tabs;
      if (i == start || friends && i == s.unread) {
        String section =
            !friends
                ? t("Conversas", "Conversations")
                : inbox
                    ? t("Não lidas", "Unread") + " (" + s.unread + ")"
                    : s.query.isEmpty() ? t("Amigos", "Friends") : t("Resultados", "Results");
        b.text(section, 72, y + 14, 15, inbox && friends ? GREEN : muted, 1, 300);
        y += 24;
      }
      if (focus) {
        b.rect(60, y, 352, 65, 11, 0xff30423f);
        b.outline(60, y, 352, 65, 11, GREEN, 2);
      }
      avatar(u, 70, y + 11, 42);
      b.text(u.label(), 125, y + 26, 17, WHITE, 2, inbox ? 192 : 254);
      if (!inbox && !u.name.isEmpty()) {
        int off = 125 + (int) b.p.measureText(u.label()) + 10;
        if (off < 320) b.text(u.name, off, y + 26, 15, SOFT, 0, 397 - off);
      }
      if (inbox) b.endText(ago(r.stamp, en), 386, y + 26, 13, SOFT, 0, 66);
      if (inbox && r.unread) b.rect(393, y + 19, 8, 8, 4, GREEN);
      b.text(
          inbox ? r.preview : u.status(en),
          125,
          y + 49,
          14,
          inbox && r.unread ? GREEN : SOFT,
          0,
          270);
      y += 68;
    }
    if (s.loading || !s.error.isEmpty()) b.text(note(""), 70, 688, 13, GREEN, 1, 336);
    if (m.stream == null && s.index > 0 && friends && s.index > s.unread) {
      Person p = s.rows.get(s.index - 1).person;
      avatar(p, 777, 225, 116);
      b.mid(p.label(), 835, 396, 37, WHITE, 2, 680);
      b.mid(p.status(en), 835, 431, 19, SOFT, 1, 670);
      b.mid(
          s.compose ? t("Abrir conversa", "Open chat") : t("Ver perfil", "View profile"),
          835,
          487,
          18,
          GREEN,
          2,
          550);
    }
  }

  void thread() {
    Person u = s.target.person;
    boolean direct = !u.id.isEmpty();
    b.c.save();
    b.c.clipRect(47, 80, 425, 243);
    b.pic(u.photo, 47, 80, 378, 210, 0, 160);
    b.fade(0, 80, 0, 243, 0xbb12161a, 0xff12161a);
    b.c.restore();
    avatar(u, 66, 101, 50);
    b.text(u.label(), 130, 122, 21, WHITE, 2, 273);
    b.text(direct ? u.status(en) : t("Grupo", "Group"), 130, 146, 14, SOFT, 0, 270);
    chip(66, 171, 108, t("Voltar", "Back"), 0, -1);
    if (direct) chip(183, 171, 173, t("Ver perfil", "View profile"), 1, 5);
    chip(365, 171, 40, "", direct ? 2 : 1, 21);
    if (s.chat.isEmpty()) {
      b.icon(7, 215, 345, 40, GREEN);
      b.mid(
          note(t("Você está iniciando um novo chat", "You're starting a new chat")),
          236,
          418,
          17,
          WHITE,
          2,
          344);
      if (!s.loading && s.error.isEmpty() && direct)
        b.mid(
            t("Digite sua primeira mensagem abaixo", "Enter your first message below"),
            236,
            446,
            15,
            muted,
            0,
            344);
    } else {
      int bottom = 594;
      for (int i = s.chat.size() - 1 - s.offset; i >= 0 && bottom > 294; i--) {
        Bubble v = s.chat.get(i);
        b.font(16, WHITE, 0);
        int width = Math.max(110, Math.min(280, Math.round(b.p.measureText(v.text)) + 32));
        int lines = Math.max(1, Math.min(3, 1 + (int) (b.p.measureText(v.text) / (width - 26))));
        int h = lines * 23 + 33, y = bottom - h, x = v.own ? 360 - width : 110;
        if (y < 225) break;
        if (v.own) b.head(m.hub.player.image, 371, bottom - 29, 30);
        else avatar(u, 69, bottom - 31, 31);
        b.rect(x, y, width, h, 14, v.own ? 0xff124e3a : panel);
        if (s.index == 1 && i == s.chat.size() - 1 - s.offset)
          b.outline(x, y, width, h, 14, GREEN, 2);
        b.para(v.text, x + 12, y + 8, width - 24, 16, lines, WHITE);
        b.endText(ago(v.stamp, en), x + width - 12, bottom - 9, 12, SOFT, 1, width - 24);
        bottom = y - 12;
      }
      b.text(note(""), 67, 614, 13, muted, 0, 335);
    }
    boolean f = s.index == 2;
    b.rect(63, 625, 346, 49, 14, f ? WHITE : panel);
    b.icon(direct ? 14 : 21, 77, 638, 23, f ? BG : GREEN);
    b.text(
        direct ? t("Enviar uma mensagem", "Send a message") : t("Atualizar grupo", "Refresh group"),
        113,
        656,
        16,
        f ? BG : WHITE,
        1,
        249);
    b.icon(16, 372, 636, 26, f ? DARK : GREEN);
  }

  void bar(int x, int y, int w, int percent) {
    b.rect(x, y, w, 4, 2, 0xff485055);
    if (percent > 0) b.rect(x, y, w * percent / 100f, 4, 2, GREEN);
  }

  void full() {
    b.c.drawColor(BG);
    if (s.mode == 6) profile();
    else wide();
  }

  void profile() {
    Person u = s.target.person;
    b.pic(u.photo, 300, 0, 980, 520, 0, 160);
    b.fade(330, 0, 1230, 0, BG, 0x66080d10, 0x6d080d10);
    b.fade(0, 0, 0, 433, 0x44080d10, 0x39080d10, BG);
    avatar(u, 62, 65, 126);
    b.text(u.label(), 219, 116, 44, WHITE, 2, 975);
    String relation =
        u.friend
            ? t("Amigo", "Friend")
            : u.requested ? t("Solicitação enviada", "Request sent") : t("Jogador", "Player");
    b.text(
        relation
            + (u.fav ? t("  ·  Favorito", "  ·  Favorite") : "")
            + (u.name.isEmpty() ? "" : "   ·   " + u.name)
            + (u.score.isEmpty() ? "" : "    ·    G " + u.score),
        222,
        152,
        18,
        GREEN,
        1,
        975);
    b.text(u.status(en), 222, 183, 18, SOFT, 0, 965);
    chip(64, 231, 185, t("Mensagem", "Message"), 0, 7);
    chip(261, 231, 146, t("Voltar", "Back"), 1, -1);
    if (!u.requested)
      chip(
          419,
          231,
          u.friend ? 145 : 286,
          s.sending
              ? t("Enviando…", "Sending…")
              : u.friend ? t("Mais  ···", "More  ···") : s.addLabel(),
          2,
          u.friend ? -1 : 12);
    if (u.friends >= 0)
      b.endText(u.friends + t(" amigos", " friends"), 1218, 257, 18, WHITE, 1, 300);
    b.text(t("Conquistas", "Achievements"), 63, 329, 25, WHITE, 2, 560);
    int n = s.card.titles.size(), total = 0;
    boolean known = n > 0;
    for (PlayerCard.Progress p : s.card.titles) {
      if (p.earned < 0) known = false;
      else total += p.earned;
    }
    b.endText(
        note(
            (known ? total + t(" desbloqueadas   ·   ", " unlocked   ·   ") : "")
                + n
                + (n == 1 ? t(" jogo", " game") : t(" jogos", " games"))),
        1217,
        328,
        16,
        muted,
        1,
        550);
    int top = Math.max(0, s.index - 3);
    for (int i = top * 3; i < Math.min(top * 3 + 9, n); i++) {
      PlayerCard.Progress p = s.card.titles.get(i);
      int x = 64 + i % 3 * 388, y = 354 + (i / 3 - top) * 108;
      b.rect(x, y, 376, 96, 11, panel);
      if (s.index == i / 3 + 1 && s.col == i % 3) b.outline(x, y, 376, 96, 11, GREEN, 3);
      if (!b.pic(p.image, x + 9, y + 9, 78, 78, 8, 160)) b.icon(6, x + 29, y + 27, 39, muted);
      b.text(p.title, x + 101, y + 30, 17, WHITE, 2, 258);
      b.points(x + 102, y + 48, 16, SOFT, BG);
      b.text(p.score(), x + 124, y + 61, 14, SOFT, 1, 103);
      b.icon(11, x + 235, y + 47, 17, SOFT);
      b.text(p.counts(), x + 259, y + 61, 14, SOFT, 1, 105);
      bar(x + 102, y + 76, 257, p.percent);
    }
    if (n == 0 && s.error.isEmpty() && !s.loading)
      b.text(t("Nenhum jogo visível", "No games visible"), 64, 379, 18, SOFT, 0, 980);
  }

  void summary(int x, int icon, String label, String value) {
    b.rect(x, 159, 373, 85, 12, 0xf51e2329);
    b.rect(x + 19, 175, 53, 53, 27, 0xff2c363b);
    if (icon == 0) b.points(x + 30, 186, 31, WHITE, BG);
    else b.icon(icon, x + 30, 186, 31, icon == 23 ? GREEN : WHITE);
    b.text(label, x + 91, 191, 15, SOFT, 1, 255);
    b.text(value, x + 90, 224, 25, WHITE, 2, 266);
  }

  void wide() {
    Awards a = s.awards;
    b.pic(a.hero.isEmpty() ? a.tile : a.hero, 225, -90, 1055, 550, 0, 1280);
    b.fade(162, 0, 1080, 0, BG, 0x15080d10);
    b.fade(0, 48, 0, 306, 0x15080d10, 0x59080d10, BG);
    if (!b.pic(a.tile, 63, 42, 89, 89, 12, 160)) b.icon(11, 79, 57, 52, GREEN);
    b.text(t("CONQUISTAS", "ACHIEVEMENTS"), 175, 74, 15, GREEN, 2, 650);
    b.text(a.name, 173, 116, 34, WHITE, 2, 1010);
    if (a.myths > 0)
      summary(64, 23, t("Conquistas Mythic", "Mythic achievements"), a.wonMyths + " / " + a.myths);
    else if (!a.base.isEmpty()) summary(64, 23, t("Jogo base", "Base game"), a.base);
    else
      summary(
          64,
          23,
          t("Progresso", "Progress"),
          a.all.isEmpty() ? "—" : (100 * a.earned / a.all.size()) + "%");
    summary(453, 11, t("Conquistas", "Achievements"), a.count());
    summary(842, 0, "Gamerscore", a.score());
    chip(64, 267, 205, a.filter == 0 ? t("Filtros", "Filters") : s.filters()[a.filter], 0, 4);
    chip(280, 267, 191, s.orders()[a.order], 1, -1);
    chip(
        482,
        267,
        474,
        a.query.isEmpty() ? t("Pesquisar conquistas", "Search achievements") : a.query,
        2,
        3);
    chip(1088, 267, 127, t("Voltar", "Back"), 3, 13);
    b.endText(a.shown.size() + " / " + a.all.size(), 1067, 293, 16, SOFT, 1, 108);
    if (a.shown.isEmpty()) empty(640, 450, 920);
    int start = Math.max(0, s.index - 5);
    for (int i = start; i < Math.min(start + 5, a.shown.size()); i++) {
      Medal v = a.shown.get(i);
      boolean f = s.index == i + 1;
      int y = 326 + (i - start) * 73;
      b.rect(64, y, 1151, 65, 9, f ? 0xff273934 : panel);
      if (f) b.outline(64, y, 1151, 65, 9, GREEN, 2);
      if (!b.pic(v.pic, 75, y + 8, 70, 49, 7, 160))
        b.icon(v.unlocked ? 11 : 24, 94, y + 16, 32, v.unlocked ? GREEN : SOFT);
      b.text(v.name, 161, y + 25, 17, WHITE, 2, 486);
      b.text(v.desc, 161, y + 48, 15, muted, 0, 489);
      b.icon(11, 678, y + 23, 18, v.rare ? GREEN : SOFT);
      b.text(v.rarityText(en), 703, y + 39, 14, v.rare ? GREEN : SOFT, 1, 149);
      bar(864, y + 31, 190, v.percent);
      b.endText(v.percent < 0 ? "—" : v.percent + "%", 1104, y + 38, 14, WHITE, 1, 46);
      b.points(1128, y + 23, 19, SOFT, BG);
      b.text(v.points < 0 || v.secret ? "—" : "" + v.points, 1155, y + 39, 16, WHITE, 1, 53);
    }
  }

  void empty(int x, int y, int w) {
    b.mid(note(t("Nenhuma conquista encontrada", "No achievements found")), x, y, 17, SOFT, 1, w);
    if (!s.error.isEmpty())
      b.mid(t("OK para tentar novamente", "OK to retry"), x, y + 36, 16, GREEN, 1, w);
  }

  void compact() {
    Awards a = s.awards;
    chip(62, 88, 40, "", 2, 25);
    chip(370, 88, 40, "", 3, 13);
    b.mid(a.name, 236, 115, 18, WHITE, 2, 249);
    b.icon(11, 95, 143, 23, GREEN);
    b.text(a.count(), 127, 162, 18, WHITE, 2, 100);
    b.rect(233, 144, 1, 22, 1, 0x77ffffff);
    b.points(259, 144, 21, WHITE, BG);
    b.text(a.score(), 287, 162, 18, WHITE, 2, 116);
    chip(62, 186, 169, s.filters()[a.filter], 0, 4);
    chip(240, 186, 170, s.orders()[a.order], 1, -1);
    int start = Math.max(0, s.index - 6);
    if (a.shown.isEmpty()) empty(236, 354, 344);
    for (int i = start; i < Math.min(start + 6, a.shown.size()); i++) {
      Medal v = a.shown.get(i);
      int y = 242 + (i - start) * 70;
      boolean f = s.index == i + 1 && !m.hub.tabs;
      if (f) {
        b.rect(59, y, 354, 66, 10, 0xff293a36);
        b.outline(59, y, 354, 66, 10, GREEN, 2);
      }
      if (!v.unlocked || !b.pic(v.pic, 69, y + 12, 44, 41, 6, 160))
        b.icon(v.unlocked ? 11 : 24, 79, y + 19, 24, v.unlocked ? GREEN : SOFT);
      b.text(v.name, 122, y + 21, 16, WHITE, 1, 274);
      b.points(122, y + 30, 15, SOFT, BG);
      b.text(
          (v.secret || v.points < 0 ? "—" : "" + v.points) + "    " + v.rarityText(en),
          144,
          y + 43,
          13,
          v.rare ? GREEN : SOFT,
          1,
          198);
      b.endText(v.percent < 0 ? "—" : v.percent + "%", 396, y + 43, 14, WHITE, 1, 49);
      bar(122, y + 53, 274, v.percent);
    }
    if (!a.shown.isEmpty())
      b.endText(Math.max(1, s.index) + " / " + a.shown.size(), 396, 682, 13, SOFT, 1, 230);
  }
}
