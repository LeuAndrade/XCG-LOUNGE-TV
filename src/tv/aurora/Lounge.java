package tv.aurora;

import static tv.aurora.Board.*;
import static tv.aurora.XboxProfile.*;

import android.graphics.Bitmap;
import android.view.InputDevice;
import java.util.*;

final class Lounge {
  final Main m;
  final Board b;
  static final int CLOSED = 0,
      MENU = 1,
      PRIVACY = 2,
      STATE = 3,
      PICS = 4,
      TAG = 5,
      CODE = 6,
      LINK = 7,
      DEVICES = 8;
  int screen, index, column, ticket, readId;
  boolean busy;
  String status = "", warning = "", entry = "", linkTitle = "", address = "", description = "";
  Bitmap qr;
  List<Photo> gallery = new ArrayList<>();
  final Deque<int[]> stack = new ArrayDeque<>();

  String t(String p, String e) {
    return m.t(p, e);
  }

  Lounge(Main m) {
    this.m = m;
    b = m.b;
  }

  boolean open() {
    return screen != CLOSED;
  }

  void reset() {
    close();
    status = "";
    readId++;
  }

  void close() {
    stack.clear();
    screen = index = column = 0;
    warning = entry = "";
    qr = null;
    ticket++;
    busy = false;
    b.invalidate();
  }

  void push(int next) {
    if (open()) stack.push(new int[] {screen, index, column});
    screen = next;
    index = column = 0;
    busy = false;
    warning = "";
    ticket++;
    b.change();
  }

  void back() {
    if (busy) {
      m.toast(t("Aguarde a resposta do Xbox", "Waiting for Xbox"));
      return;
    }
    if (stack.isEmpty()) {
      close();
      return;
    }
    if (screen == CODE || screen == TAG) entry = "";
    int[] old = stack.pop();
    screen = old[0];
    index = old[1];
    column = old[2];
    qr = null;
    ticket++;
    warning = "";
    b.change();
  }

  void popup() {
    close();
    push(MENU);
    if (m.hub.player.tag.isEmpty()) m.hub.loadCard(false);
    readStatus();
  }

  void readStatus() {
    if (!m.account.saved()) return;
    int id = ++readId, gen = m.account.generation;
    XboxProfile api = new XboxProfile(m.account);
    m.io.execute(
        () -> {
          try {
            String state = api.readPresence();
            m.post(
                () -> {
                  if (id == readId && gen == m.account.generation) {
                    status = state;
                    b.invalidate();
                  }
                });
          } catch (Exception ignored) {
          }
        });
  }

  String statusText() {
    return status.isEmpty() ? t("Definir status", "Set status") : Languages.local(status);
  }

  void presence() {
    push(STATE);
    index = "Offline".equals(status) ? 1 : 0;
    if (status.isEmpty()) readStatus();
  }

  interface Action {
    Runnable run(XboxProfile api) throws Exception;
  }

  void execute(Action f) {
    if (busy) return;
    int seq = ++ticket, gen = m.account.generation;
    busy = true;
    warning = "";
    b.invalidate();
    XboxProfile api = new XboxProfile(m.account);
    m.io.execute(
        () -> {
          try {
            Runnable done = f.run(api);
            m.post(
                () -> {
                  if (gen == m.account.generation && seq == ticket) {
                    busy = false;
                    done.run();
                    b.invalidate();
                  }
                });
          } catch (Exception e) {
            m.post(
                () -> {
                  if (seq != ticket || gen != m.account.generation) return;
                  busy = false;
                  warning =
                      t("Xbox não confirmou a ação • ", "Xbox did not confirm • ") + Net.error(e);
                  if (screen == TAG)
                    warning =
                        t(
                            "Não foi possível confirmar a disponibilidade. Tente outro nome ou use"
                                + " o QR.",
                            "Could not verify availability. Try another name or use the QR.");
                  b.invalidate();
                });
          }
        });
  }

  void setStatus() {
    final boolean offline = index == 1;
    readId++;
    execute(
        api -> {
          String result = api.changePresence(offline);
          return () -> {
            status = result;
            if (!status.equals(offline ? "Offline" : "Online")) {
              warning =
                  t("O Xbox não confirmou o novo status.", "Xbox did not confirm the new status.");
              return;
            }
            m.hub.player.presence = result;
            back();
            m.toast(Languages.local(result));
          };
        });
  }

  void pictures() {
    push(PICS);
    if (!gallery.isEmpty()) return;
    int seq = ticket;
    m.io.execute(
        () -> {
          try {
            List<Photo> list = XboxProfile.gallery(m);
            m.post(
                () -> {
                  if (ticket == seq) {
                    gallery = list;
                    b.invalidate();
                  }
                });
          } catch (Exception ex) {
            m.post(
                () -> {
                  if (ticket == seq) {
                    warning = t("Galeria indisponível", "Gallery unavailable");
                    b.invalidate();
                  }
                });
          }
        });
  }

  void choose() {
    Photo photo = gallery.get(index);
    m.confirm(
        t("Usar esta imagem no seu perfil Xbox?", "Use this picture on your Xbox profile?"),
        () ->
            execute(
                api -> {
                  api.picture(photo);
                  return () -> {
                    m.hub.cardRequest++;
                    m.hub.player.image = photo.small;
                    back();
                    m.toast(t("Imagem atualizada", "Picture updated"));
                  };
                }));
  }

  void accountSettings() {
    close();
    m.settings();
    m.hub.group = 2;
    m.hub.sidebar = false;
    b.choice = 0;
    m.updateSettings();
  }

  void profile(boolean medals) {
    close();
    m.social(0);
    if (medals) {
      if (!m.hub.player.titles.isEmpty()) m.hub.profileRow = 2;
      else m.hub.jumpToAwards = true;
    }
  }

  void logout() {
    if (m.stream != null) {
      m.toast(t("Encerre a partida para sair da conta.", "End the game to sign out."));
      return;
    }
    int choice = b.choice;
    b.choice = 8;
    m.setting(1, true);
    b.choice = choice;
  }

  void link(String title, String url, String desc) {
    linkTitle = title;
    address = url;
    description = desc;
    qr = Main.qr(url);
    push(LINK);
  }

  void official(String title, String url) {
    link(
        title,
        url,
        t(
            "Leia o QR com o celular e confirme na sua conta Microsoft. A TV continuará nesta"
                + " tela.",
            "Scan with your phone and confirm with your Microsoft account. The TV will stay on this"
                + " screen."));
  }

  void tagSite() {
    official(t("Alterar gamertag", "Change gamertag"), "https://social.xbox.com/changegamertag");
  }

  void tag() {
    String name = entry.trim();
    if (!validTag(name)) {
      warning =
          t(
              "Use de 1 a 15 caracteres e comece com uma letra.",
              "Use 1 to 15 characters starting with a letter.");
      return;
    }
    execute(
        api -> {
          Reservation r = api.reserve(name);
          return () -> {
            if (!r.free) {
              link(
                  t("Concluir no Xbox", "Continue with Xbox"),
                  "https://social.xbox.com/changegamertag",
                  t(
                      "A alteração gratuita não foi confirmada. Confira a disponibilidade e o preço"
                          + " no celular.",
                      "A free change was not confirmed. Check availability and pricing on your"
                          + " phone."));
              return;
            }
            m.confirm(
                t(
                        "Usar a alteração gratuita para mudar sua gamertag para ",
                        "Use your free change to switch your gamertag to ")
                    + r.unique
                    + "?",
                () ->
                    execute(
                        a -> {
                          a.apply(r);
                          return () -> {
                            m.hub.cardRequest++;
                            m.hub.player.tag = r.unique;
                            entry = "";
                            back();
                            m.toast(t("Gamertag atualizada", "Gamertag updated"));
                          };
                        }));
          };
        });
  }

  void edit(boolean code) {
    m.input(
        code ? t("Inserir código", "Enter code") : t("Nova gamertag", "New gamertag"),
        entry,
        code ? 35 : 15,
        value -> {
          if (value == null) return;
          entry = value.trim();
          warning = "";
          if (code) {
            String v = XboxProfile.code(entry);
            if (v.isEmpty())
              warning = t("Confira os 25 caracteres do código.", "Check the 25 characters.");
            else {
              entry = v;
              index = 1;
            }
          } else if (!validTag(entry))
            warning =
                t("Verifique o nome antes de continuar.", "Check your name before continuing.");
          else index = 2;
          b.invalidate();
        });
  }

  String[] accountItems() {
    return new String[] {
      t("Obter o Xbox Game Pass", "Get Xbox Game Pass"),
      t("Exibir perfil", "View profile"),
      t("Resgatar um código", "Redeem a code"),
      t("Alterar a imagem do jogador", "Change gamerpic"),
      t("Alterar gamertag", "Change gamertag"),
      t("Privacidade e segurança", "Privacy and safety"),
      t("Histórico de licenças de disco para digital", "Disc-to-digital license history"),
      t("Assinaturas", "Subscriptions"),
      t("Amigos", "Friends"),
      t("Bate-papo", "Chat"),
      t("Sair da conta", "Sign out")
    };
  }

  void account(int i) {
    String title = accountItems()[i];
    switch (i) {
      case 0:
        official(title, "https://www.xbox.com/pt-br/xbox-game-pass");
        break;
      case 1:
        profile(false);
        break;
      case 2:
        entry = "";
        push(CODE);
        break;
      case 3:
        pictures();
        break;
      case 4:
        entry = "";
        push(TAG);
        break;
      case 5:
        push(PRIVACY);
        readStatus();
        break;
      case 6:
        official(
            title, "https://play.xbox.com/pt-br/dialog/settings/disc-to-digital-license-history");
        break;
      case 7:
        official(title, "https://account.microsoft.com/services");
        break;
      case 8:
        close();
        m.social(1);
        break;
      case 9:
        close();
        m.social(3);
        break;
      case 10:
        logout();
        break;
    }
  }

  String[] menuLabels() {
    return new String[] {
      t("Acessórios e jogo remoto", "Accessories and remote play"),
      t("Configurações", "Settings"),
      t("Resgatar um código", "Redeem a code"),
      t("Assinatura", "Subscription"),
      t("Ajuda e comentários", "Help and feedback"),
      t("Sair", "Sign out")
    };
  }

  void menuChoice() {
    switch (index) {
      case 0:
        profile(false);
        break;
      case 1:
        presence();
        break;
      case 2:
        if (column == 0) profile(true);
        else official("Microsoft Rewards", "https://rewards.bing.com/");
        break;
      case 3:
        official(
            t("Ofertas e créditos", "Offers and credits"),
            "https://account.microsoft.com/billing/payments");
        break;
      case 4:
        push(DEVICES);
        break;
      case 5:
        accountSettings();
        break;
      case 6:
        account(2);
        break;
      case 7:
        account(7);
        break;
      case 8:
        official(menuLabels()[4], "https://support.xbox.com/pt-BR");
        break;
      case 9:
        logout();
        break;
    }
  }

  String[] privacyLabels() {
    return new String[] {
      statusText(),
      t("Compartilhamento do nome real", "Real name sharing"),
      t("Segurança, privacidade e mensagens", "Safety, privacy and messages"),
      t("Ajuda sobre segurança e privacidade", "Safety and privacy help")
    };
  }

  void key(int dx, int dy, boolean ok) {
    if (busy) return;
    if (screen == PICS) {
      if (gallery.isEmpty()) return;
      int next = index + dy * 7 + dx;
      if (next >= 0 && (dy != 0 || next / 7 == index / 7))
        index = Math.min(gallery.size() - 1, next);
      if (ok) choose();
      return;
    }
    int max =
        screen == MENU
            ? 9
            : screen == PRIVACY || screen == TAG
                ? 3
                : screen == STATE || screen == DEVICES ? 1 : screen == CODE ? 2 : 0;
    index = Math.max(0, Math.min(max, index + dy));
    if (screen == MENU && index == 2) column = Math.max(0, Math.min(1, column + dx));
    else column = 0;
    if (!ok) return;
    switch (screen) {
      case MENU:
        menuChoice();
        break;
      case STATE:
        setStatus();
        break;
      case PRIVACY:
        if (index == 0) presence();
        else
          official(
              privacyLabels()[index],
              index == 3
                  ? "https://support.xbox.com/pt-BR/help/family-online-safety/online-safety/manage-online-safety-and-privacy-settings-xbox-one"
                  : "https://aka.ms/xboxprivacysettings");
        break;
      case CODE:
        if (index == 0) edit(true);
        else if (index == 1) {
          if (!entry.isEmpty() && XboxProfile.code(entry).isEmpty()) {
            warning = t("Confira os 25 caracteres.", "Check the 25 characters.");
            return;
          }
          link(
              t("Finalizar o resgate", "Complete redemption"),
              "https://redeem.microsoft.com/",
              t(
                  "Digite o código no celular e confira a conta e o produto antes de confirmar. O"
                      + " QR contém apenas o endereço da Microsoft.",
                  "Enter the code on your phone. Check your account and product before confirming."
                      + " The QR only contains Microsoft's address."));
        } else {
          entry = "";
          back();
        }
        break;
      case TAG:
        if (index == 0) edit(false);
        else if (index == 1) {
          Random r = new Random();
          entry =
              new String[] {"Solar", "Vento", "Nexus", "Vega", "Pixel", "Brisa"}[r.nextInt(6)]
                  + (1000 + r.nextInt(9000));
          warning = "";
          index = 2;
        } else if (index == 2) tag();
        else tagSite();
        break;
      case LINK:
        back();
        break;
      case DEVICES:
        if (index == 0) back();
        else
          official(
              t("Jogo remoto", "Remote play"), "https://www.xbox.com/pt-BR/consoles/remote-play");
        break;
    }
  }

  static final int TILE = 0xff22282e, ACCENT = 0xff107747;

  void draw() {
    b.rect(0, 0, 1280, 720, 0, screen == MENU ? 0x72030709 : 0xb0030709);
    if (screen == MENU) drawer();
    else if (screen == PICS) galleryView();
    else if (screen == LINK) linkView();
    else dialog();
    if (busy || !warning.isEmpty()) {
      b.rect(218, 628, 844, 55, 14, 0xff27302e);
      b.mid(
          busy ? t("Aguardando o Xbox…", "Waiting for Xbox…") : warning,
          640,
          663,
          18,
          busy ? GREEN : WHITE,
          1,
          798);
    }
  }

  void item(int x, int y, int w, int i, int icon, String label) {
    boolean f = index == i;
    b.rect(x, y, w, 46, 11, f ? ACCENT : TILE);
    if (f) b.outline(x, y, w, 46, 11, GREEN, 2);
    if (icon >= 0) b.icon(icon, x + 15, y + 12, 22, f ? WHITE : SOFT);
    b.text(label, x + (icon >= 0 ? 50 : 17), y + 30, 18, WHITE, 1, w - 92);
    b.icon(16, x + w - 36, y + 12, 22, f ? WHITE : SOFT);
  }

  void metric(int x, int width, int i, int col, String title, String number, int symbol) {
    boolean focus = index == i && column == col;
    b.rect(x, 274, width, 69, 12, focus ? ACCENT : 0xff22282e);
    if (focus) b.outline(x, 274, width, 69, 12, GREEN, 2);
    if (symbol == 0) b.points(x + 27, 287, 21, WHITE, BG);
    else b.icon(symbol, x + 22, 285, 25, GREEN);
    b.text(number, x + 57, 304, 18, WHITE, 2, width - 67);
    b.mid(title, x + width / 2, 331, 16, focus ? WHITE : SOFT, 1, width - 12);
  }

  void drawer() {
    PlayerCard p = m.hub.player;
    int x = 849;
    b.rect(829, 71, 420, 626, 20, 0xff101518);
    b.c.save();
    b.c.clipRect(830, 81, 1248, 263);
    b.pic(p.image, 830, 81, 418, 240, 0, 160);
    b.fade(0, 80, 0, 264, 0x9c29302d, 0xf0101518, 0xff101518);
    b.c.restore();
    b.outline(829, 71, 420, 626, 20, 0x38ffffff, 1);
    if (index == 0) b.outline(845, 86, 388, 121, 14, GREEN, 2);
    b.head(p.image, x + 12, 99, 94);
    if (!status.isEmpty()) {
      b.rect(x + 83, 165, 25, 25, 13, status.equals("Online") ? ACCENT : GRAY);
      b.icon(status.equals("Online") ? 17 : 13, x + 86, 168, 19, WHITE);
    }
    b.text(
        p.tag.isEmpty() ? t("Meu perfil", "My profile") : p.tag, x + 126, 135, 23, WHITE, 2, 245);
    b.text(t("Exibir perfil", "View profile"), x + 126, 168, 17, GREEN, 1, 217);
    b.icon(16, 1190, 148, 23, GREEN);
    item(x, 216, 380, 1, 5, statusText());
    metric(x, 185, 2, 0, t("Conquistas", "Achievements"), p.score.isEmpty() ? "—" : p.score, 0);
    metric(x + 195, 185, 2, 1, "Rewards", t("Consultar", "View"), 11);
    item(x, 353, 380, 3, 2, t("Ofertas e créditos", "Offers and credits"));
    String[] labels = menuLabels();
    int[] icons = {6, 4, 14, 1, 7, 15};
    for (int k = 0; k < labels.length; k++) {
      int y = 411 + 45 * k;
      boolean f = index == k + 4;
      if (f) {
        b.rect(x, y, 380, 41, 10, ACCENT);
        b.outline(x, y, 380, 41, 10, GREEN, 2);
      }
      b.icon(icons[k], x + 15, y + 10, 21, f ? WHITE : SOFT);
      b.text(labels[k], x + 50, y + 27, 17, WHITE, 1, 291);
      if (k != 5) b.icon(16, x + 344, y + 9, 22, SOFT);
    }
  }

  void shell(String title) {
    b.rect(264, 121, 752, 476, 22, 0xff151a1f);
    b.outline(264, 121, 752, 476, 22, 0x30ffffff, 1);
    b.text(title, 303, 184, 29, WHITE, 2, 620);
    b.icon(13, 951, 160, 28, SOFT);
  }

  void dialog() {
    if (screen == STATE) {
      shell(t("Como aparecer no Xbox", "How to appear on Xbox"));
      b.para(
          t(
              "Escolha o status que outras pessoas verão na rede Xbox.",
              "Choose how others see your status on Xbox."),
          304,
          215,
          650,
          19,
          2,
          SOFT);
      item(303, 296, 672, 0, status.equals("Online") ? 17 : 5, Languages.local("Online"));
      item(
          303,
          359,
          672,
          1,
          status.equals("Offline") ? 17 : 5,
          t("Aparecer offline", "Appear offline"));
      b.text(
          t("Status atual  ·  ", "Current status  ·  ") + (status.isEmpty() ? "—" : status),
          304,
          514,
          17,
          GREEN,
          1,
          650);
    } else if (screen == PRIVACY) {
      shell(t("Segurança e privacidade", "Safety and privacy"));
      String[] labels = privacyLabels();
      for (int i = 0; i < 4; i++) item(303, 226 + 65 * i, 672, i, i == 0 ? 5 : 23, labels[i]);
      b.para(
          t(
              "Gerencie os dados compartilhados na conta Xbox pelo QR do celular.",
              "Manage shared information on your Xbox account using the QR code."),
          305,
          512,
          668,
          17,
          2,
          SOFT);
    } else if (screen == CODE) {
      shell(t("Resgatar um código ou cartão-presente", "Redeem a code or gift card"));
      b.para(
          t(
              "Confira os 25 caracteres na TV ou vá direto ao QR. A confirmação é feita na"
                  + " Microsoft pelo celular.",
              "Check 25 characters here or go straight to the QR. Confirm with Microsoft on your"
                  + " phone."),
          305,
          218,
          656,
          18,
          3,
          SOFT);
      item(303, 313, 672, 0, 14, entry.isEmpty() ? "XXXXX-XXXXX-XXXXX-XXXXX-XXXXX" : entry);
      item(303, 408, 672, 1, 1, t("Continuar com QR", "Continue with QR"));
      item(303, 469, 672, 2, 13, t("Cancelar", "Cancel"));
    } else if (screen == TAG) {
      shell(t("Escolher sua nova gamertag", "Choose your new gamertag"));
      b.text(
          t("Gamertag atual   ·   ", "Current gamertag   ·   ") + m.hub.player.tag,
          304,
          228,
          18,
          GREEN,
          1,
          654);
      item(
          303,
          256,
          672,
          0,
          14,
          entry.isEmpty() ? t("Personalizar a gamertag", "Customize gamertag") : entry);
      b.text(
          t(
              "Até 15 caracteres. Comece com uma letra.",
              "Up to 15 characters. Start with a letter."),
          304,
          334,
          16,
          SOFT,
          1,
          500);
      b.endText(entry.length() + " / 15", 968, 334, 16, SOFT, 1, 100);
      item(303, 357, 672, 1, 21, t("Sugerir nome aleatório", "Suggest a name"));
      item(303, 415, 672, 2, 17, t("Verificar disponibilidade", "Check availability"));
      item(303, 473, 672, 3, 1, t("Continuar no celular", "Continue on phone"));
      b.text(
          t(
              "Você confirma antes da troca. Alterações pagas exigem o celular.",
              "Confirm before changing. Paid changes require your phone."),
          304,
          557,
          16,
          SOFT,
          1,
          674);
    } else {
      shell(t("Acessórios e jogo remoto", "Accessories and remote play"));
      ArrayList<String> pads = new ArrayList<>();
      for (int id : InputDevice.getDeviceIds()) {
        InputDevice d = InputDevice.getDevice(id);
        if (d != null && !d.isVirtual() && d.supportsSource(InputDevice.SOURCE_GAMEPAD))
          pads.add(d.getName());
      }
      b.para(
          pads.isEmpty()
              ? t("Nenhum controle conectado", "No gamepad connected")
              : String.join("   ·   ", pads),
          305,
          236,
          660,
          20,
          4,
          SOFT);
      item(303, 373, 672, 0, 25, t("Voltar", "Back"));
      item(303, 438, 672, 1, 6, t("Como configurar o jogo remoto", "Set up remote play"));
    }
  }

  void galleryView() {
    b.rect(145, 42, 990, 637, 23, 0xff161b20);
    b.text(t("Escolher imagem do jogador", "Choose gamerpic"), 191, 104, 31, WHITE, 2, 627);
    b.head(m.hub.player.image, 927, 62, 58);
    b.text(t("Atual", "Current"), 1001, 99, 17, SOFT, 1, 113);
    if (gallery.isEmpty()) {
      b.mid(t("Buscando imagens…", "Loading images…"), 640, 342, 23, WHITE, 1, 720);
      return;
    }
    int start = Math.max(0, index / 7 - 3) * 7;
    for (int i = start; i < Math.min(gallery.size(), start + 28); i++) {
      int x = 195 + i % 7 * 130, y = 143 + (i - start) / 7 * 119;
      Photo p = gallery.get(i);
      b.rect(x, y, 100, 100, 50, GRAY);
      if (!b.pic(p.small, x, y, 100, 100, 50, 96)) b.icon(5, x + 30, y + 30, 40, SOFT);
      if (index == i) b.outline(x - 5, y - 5, 110, 110, 56, GREEN, 4);
    }
    b.text(
        t("OK   Escolher      Voltar   Cancelar", "OK   Choose      Back   Cancel"),
        193,
        648,
        17,
        SOFT,
        1,
        644);
    b.endText((index + 1) + " / " + gallery.size(), 1080, 648, 17, GREEN, 1, 211);
  }

  void linkView() {
    b.rect(157, 127, 966, 463, 22, 0xff161d21);
    b.text(linkTitle, 199, 203, 27, WHITE, 2, 537);
    b.para(description, 201, 246, 504, 20, 5, SOFT);
    if (!stack.isEmpty() && stack.peek()[0] == CODE && !entry.isEmpty())
      b.text(entry, 200, 395, 21, WHITE, 2, 539);
    b.text(android.net.Uri.parse(address).getHost(), 200, 449, 17, GREEN, 1, 522);
    b.button(t("Voltar", "Back"), 201, 489, 173, true, false);
    if (qr != null) {
      b.fill(WHITE);
      b.c.drawBitmap(qr, 763, 202, b.p);
    }
  }
}
