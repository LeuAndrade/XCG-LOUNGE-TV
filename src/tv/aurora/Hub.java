package tv.aurora;

import static tv.aurora.Board.*;
import static tv.aurora.Net.*;

import android.animation.ValueAnimator;
import android.provider.Settings;
import java.util.*;
import org.json.*;

final class Hub {
  final Main m;
  final Board b;

  Hub(Main m, Board b) {
    this.m = m;
    this.b = b;
  }

  String t(String a, String e) {
    return m.t(a, e);
  }

  int group, serverIndex, guideTab, profileRow, profileCol, cardRequest;
  boolean jumpToAwards;
  boolean sidebar, picking, tabs, loading, fromProfile;
  String regionNote = "", achievementId = "", achievementName = "";
  Regions regions;
  PlayerCard player = new PlayerCard();
  HashMap<Integer, String> avatars = new HashMap<>();

  String[] categories() {
    return new String[] {
      t("Transmissão", "Streaming"),
      t("Rede e servidores", "Network & servers"),
      t("Conta", "Account"),
      t("Sistema", "System")
    };
  }

  String automatic() {
    return t("Automático", "Automatic");
  }

  String selected() {
    return m.pref.getString("server", "");
  }

  String serverName() {
    if (selected().isEmpty()) return automatic();
    Regions.Site s = regions == null ? null : regions.find(selected());
    return s == null ? m.pref.getString("serverName", selected()) : s.name;
  }

  void reset() {
    player = new PlayerCard();
    avatars.clear();
    m.community = null;
    m.peer = m.peerName = "";
    cardRequest++;
    regions = null;
    loading = false;
    regionNote = "";
    b.mini.clear();
    m.pref.edit().remove("server").remove("serverName").apply();
  }

  void refreshServers() {
    if (loading) return;
    if (!m.account.saved()) {
      regionNote =
          t(
              "Entre no Xbox para consultar as regiões da conta.",
              "Sign in to see your Xbox regions.");
      return;
    }
    if (m.stream != null) {
      regionNote =
          t(
              "A troca de região vale para a próxima sessão.",
              "The new region applies next session.");
      return;
    }
    loading = true;
    regionNote = t("Consultando o Xbox…", "Checking Xbox…");
    int gen = m.account.generation;
    m.io.execute(
        () -> {
          try {
            Regions fresh = new Regions(m.account.cloud());
            m.post(
                () -> {
                  if (gen != m.account.generation) return;
                  loading = false;
                  regions = fresh;
                  regionNote =
                      fresh.find(selected()) == null
                          ? t(
                              "A seleção está indisponível. Escolha outra região.",
                              "Selection unavailable. Pick another region.")
                          : "";
                  if (picking) syncIndex();
                  if (b.page == SET) m.updateSettings();
                });
          } catch (Exception e) {
            m.post(
                () -> {
                  if (gen != m.account.generation) return;
                  loading = false;
                  regionNote =
                      t("Falha ao buscar regiões • ", "Regions unavailable • ") + Net.error(e);
                  b.invalidate();
                });
          }
        });
  }

  void syncIndex() {
    serverIndex = 0;
    if (regions != null && !selected().isEmpty()) {
      int i = regions.all.indexOf(regions.find(selected()));
      if (i >= 0) serverIndex = i + 1;
    }
  }

  void enter() {
    fromProfile = b.page == SOCIAL && m.socialMode == 0;
    m.request++;
    b.go(SET);
    group = 0;
    sidebar = picking = false;
    m.updateSettings();
    if (m.stream == null && m.account.saved() && player.tag.isEmpty()) loadCard(false);
  }

  void applyAnimation() {
    b.animate =
        m.get("motion", 0) == 0
            && ValueAnimator.areAnimatorsEnabled()
            && Settings.Global.getFloat(
                    m.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1)
                > 0;
  }

  void entries() {
    if (group == 0) {
      b.lines = new ArrayList<>(b.lines.subList(0, 6));
      return;
    }
    if (group == 1)
      b.lines =
          new ArrayList<>(
              Arrays.asList(
                  t("Servidor", "Server") + "\t" + serverName(),
                  t("Atualizar servidores", "Refresh servers"),
                  t("Teste de rede", "Network test")));
    if (group == 2) {
      b.lines = new ArrayList<>();
      if (m.account.saved()) b.lines.addAll(Arrays.asList(m.lounge.accountItems()));
      else b.lines.add(t("Entrar com QR Code", "Sign in with QR code"));
    }
    if (group == 3)
      b.lines =
          new ArrayList<>(
              Arrays.asList(
                  t("Idioma", "Language") + "\t" + m.languageLabel(),
                  t("Animações", "Animations")
                      + "\t"
                      + (m.get("motion", 0) == 0
                          ? t("Seguir o Android", "Android default")
                          : t("Desativadas", "Off"))));
  }

  String help() {
    if (group == 0 && m.stream != null && b.choice != 5)
      return t(
          "Alterações de vídeo entram em vigor na próxima partida.",
          "Video changes take effect next session.");
    if (group == 0)
      return b.choice == 5
          ? t(
              "Mostra FPS, resolução, bitrate e tempo de resposta durante a partida.",
              "Show FPS, resolution, bitrate and response time during a game.")
          : m.hint();
    if (group == 1) {
      if (b.choice == 2)
        return b.note.isEmpty()
            ? t(
                "Mede a resposta HTTP e o download de uma imagem da Microsoft. A latência do jogo"
                    + " pode variar.",
                "Test HTTP response and image download. Game latency may vary.")
            : b.note.replace("\n", "    •    ");
      if (!regionNote.isEmpty()) return regionNote;
      if (m.stream != null)
        return t("A seleção se aplica à próxima partida.", "Selection applies to the next game.");
      if (regions != null)
        return t("Região padrão do Xbox   •   ", "Xbox default   •   ") + regions.find("").name;
      return t(
          "Consulte as regiões disponíveis para a sua conta.",
          "See regions available for your account.");
    }
    if (group == 2)
      return t(
          "O perfil e a biblioteca usam a conta Xbox conectada nesta TV.",
          "Your profile and library use the Xbox account on this TV.");
    return t("As preferências ficam salvas nesta TV.", "Preferences are saved on this TV.");
  }

  void settingsKey(int dx, int dy, boolean ok) {
    if (picking) {
      int count = regions == null ? 0 : regions.all.size();
      serverIndex = Math.max(0, Math.min(count, serverIndex + dy));
      if (ok) {
        Regions.Site s = serverIndex == 0 ? null : regions.all.get(serverIndex - 1);
        m.pref
            .edit()
            .putString("server", s == null ? "" : s.id)
            .putString("serverName", s == null ? "" : s.name)
            .apply();
        picking = false;
        regionNote = "";
        m.updateSettings();
      } else if (dx < 0) picking = false;
      return;
    }
    if (sidebar) {
      if (dy != 0) {
        group = Math.max(0, Math.min(3, group + dy));
        b.choice = 0;
        b.note = "";
        m.updateSettings();
        if (group == 1 && regions == null) refreshServers();
      }
      if (dx > 0 || ok) sidebar = false;
      return;
    }
    if (dx < 0) {
      sidebar = true;
      return;
    }
    b.choice = Math.max(0, Math.min(b.lines.size() - 1, b.choice + dy));
    if (!ok && dx == 0) return;
    if (group == 0) {
      m.setting(1, true);
      if (b.choice == 5 && m.stream != null) {
        m.stream.statsOn = m.get("hud", 0) == 1;
        m.stats.setVisibility(android.view.View.GONE);
      }
      return;
    }
    if (group == 1) {
      if (b.choice == 0) {
        if (!m.account.saved()) {
          m.showLogin(SET);
          return;
        }
        if (regions == null) refreshServers();
        syncIndex();
        picking = true;
      } else if (b.choice == 1) {
        if (m.account.saved()) refreshServers();
        else m.showLogin(SET);
      } else if (m.stream == null) m.network();
      else
        b.note =
            t(
                "Encerre a transmissão antes de testar a rede.",
                "End streaming before running a network test.");
    } else if (group == 2) {
      if (!m.account.saved()) {
        m.showLogin(SET);
        return;
      }
      if (ok) m.lounge.account(b.choice);
    } else if (group == 3) {
      if (b.choice == 0) {
        if (ok) m.selectLanguage();
      } else {
        m.cycle("motion", 0, 2, 1);
        applyAnimation();
        m.updateSettings();
      }
    }
  }

  void acceptCard(PlayerCard data, boolean full) {
    if (!full && !player.tag.isEmpty()) {
      if (!data.image.isEmpty()) player.image = data.image;
      if (!data.score.isEmpty()) player.score = data.score;
      if (!data.name.isEmpty()) player.name = data.name;
    } else {
      if (data.image.isEmpty() && data.tag.equals(player.tag)) data.image = player.image;
      player = data;
    }
  }

  void loadCard(boolean full) {
    if (!m.account.saved()) return;
    int gen = m.account.generation, ticket = ++cardRequest;
    Store snapshot = m.store;
    m.io.execute(
        () -> {
          PlayerCard data = new PlayerCard();
          try {
            try {
              data.parse(
                  m.account.social(
                      "profile.xboxlive.com/users/me/profile/settings?settings=Gamertag,Gamerscore,GameDisplayName,GameDisplayPicRaw",
                      3));
            } catch (Exception ex) {
              if (m.account.xid.isEmpty()) throw ex;
            }
            if (data.image.isEmpty() || data.tag.isEmpty()) {
              SocialData.Person person =
                  new XboxSocial(m).detail(new SocialData.Person(Net.obj("xuid", m.account.xid)));
              if (!person.tag.isEmpty()) data.tag = person.tag;
              if (!person.photo.isEmpty()) data.image = person.photo;
              if (!person.score.isEmpty()) data.score = person.score;
              if (data.tag.isEmpty()) throw new java.io.IOException("Xbox");
            }
            if (full) {
              PlayerCard basic = new PlayerCard();
              basic.tag = data.tag;
              basic.name = data.name;
              basic.score = data.score;
              basic.image = data.image;
              m.post(
                  () -> {
                    if (ticket == cardRequest
                        && gen == m.account.generation
                        && player.tag.isEmpty()) {
                      player = basic;
                      if (b.page == SOCIAL && m.socialMode == 0) b.note = "";
                      b.invalidate();
                    }
                  });
            }
            if (full && m.stream == null && m.account.xid.matches("[0-9]+")) {
              String root = "users/xuid(" + m.account.xid + ")";
              try {
                data.history(
                    m.account.social(
                        "titlehub.xboxlive.com/"
                            + root
                            + "/titles/titleHistory/decoration/achievement,image?maxItems=100",
                        2),
                    snapshot);
              } catch (Exception ignored) {
              }
              if (m.stream == null)
                try {
                  data.presence =
                      val(m.account.social("userpresence.xboxlive.com/" + root, 3), "state");
                } catch (Exception ignored) {
                }
            }
            m.post(
                () -> {
                  if (gen != m.account.generation || ticket != cardRequest) return;
                  acceptCard(data, full);
                  if (jumpToAwards && b.page == SOCIAL && m.socialMode == 0) {
                    jumpToAwards = false;
                    if (!player.titles.isEmpty()) profileRow = 2;
                  }
                  if (b.page == SOCIAL && m.socialMode == 0) b.note = "";
                  if (profileRow >= 2 && (profileRow - 2) * 3 + profileCol >= player.titles.size())
                    profileRow = profileCol = 0;
                  b.invalidate();
                });
          } catch (Exception e) {
            m.post(
                () -> {
                  if (ticket == cardRequest
                      && gen == m.account.generation
                      && b.page == SOCIAL
                      && m.socialMode == 0) {
                    b.note = t("Perfil indisponível • ", "Profile unavailable • ") + Net.error(e);
                    b.invalidate();
                  }
                });
          }
        });
  }

  void profile() {
    jumpToAwards = false;
    if (m.stream == null) m.lounge.readStatus();
    b.lines.addAll(
        Arrays.asList(
            t("Amigos", "Friends"),
            t("Bate-papo", "Chat"),
            t("Conquistas", "Achievements"),
            t("Configurações", "Settings"),
            t("Sair do jogo", "End game")));
    profileRow = profileCol = 0;
    if (player.tag.isEmpty()) b.note = t("Carregando perfil…", "Loading profile…");
    if (player.tag.isEmpty() || m.stream == null) loadCard(m.stream == null);
  }

  void profileKey(int dx, int dy, boolean ok) {
    List<Store.Game> games = m.recent();
    int count = player.titles.size();
    int last = count > 0 ? 2 + (count - 1) / 3 : games.isEmpty() ? 0 : 1;
    if (dy != 0) {
      int next = profileRow + dy;
      if (next == 1 && games.isEmpty()) next += dy;
      if (next >= 0 && next <= last) {
        profileRow = next;
        profileCol = 0;
      }
    }
    int max =
        profileRow == 0
            ? 5
            : profileRow == 1 ? games.size() : Math.min(3, count - (profileRow - 2) * 3);
    profileCol = Math.max(0, Math.min(max - 1, profileCol + dx));
    if (!ok || max <= 0) return;
    if (profileRow == 0) {
      if (profileCol == 0) m.lounge.presence();
      else if (profileCol == 1) m.social(1);
      else if (profileCol == 2) m.social(3);
      else if (profileCol == 3) m.settings();
      else m.social(0);
    } else if (profileRow == 1) {
      m.open(games.get(profileCol));
    } else {
      PlayerCard.Progress p = player.titles.get((profileRow - 2) * 3 + profileCol);
      achievementId = p.id;
      achievementName = p.title;
      m.social(2);
    }
  }

  void tab(int index) {
    if (index == 4) {
      if (m.stream != null) m.resumePlay();
      else m.browse(HOME);
      return;
    }
    if (index == 0) {
      if (m.stream != null) m.guide();
      else m.browse(HOME);
    } else m.social(index == 1 ? 1 : index == 2 ? 3 : 0);
  }

  void paneKey(int dx, int dy, boolean ok) {
    if (b.page == SOCIAL && m.socialMode == 0 && m.stream == null) {
      profileKey(dx, dy, ok);
      return;
    }
    if (dx != 0) {
      if (tabs) {
        b.col = Math.floorMod(b.col + dx, 5);
      } else tab(Math.floorMod(guideTab + dx, 4));
      return;
    }
    if (!tabs && b.choice == 0 && dy < 0) {
      tabs = true;
      b.col = guideTab;
      return;
    }
    if (tabs) {
      if (dy > 0) tabs = false;
      else if (ok) tab(b.col);
      return;
    }
    b.choice = Math.max(0, Math.min(b.lines.size() - 1, b.choice + dy));
    if (ok) {
      if (b.page == GUIDE) m.guideAction();
      else m.socialSelect();
    }
  }
}
