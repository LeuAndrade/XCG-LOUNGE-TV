package tv.aurora;

import static tv.aurora.Board.*;
import static tv.aurora.Net.*;
import static tv.aurora.SocialData.*;

import android.app.AlertDialog;
import java.util.*;

final class Community {
  final Main m;
  final Board b;
  final XboxSocial service;
  final int mode;
  int index, col, unread, offset;
  boolean loading, sending, fromProfile, compose;
  String error = "", query = "";
  Community prev;
  ArrayList<Row> rows = new ArrayList<>();
  List<Bubble> chat = new ArrayList<>();
  PlayerCard card = new PlayerCard();
  Row target;
  Awards awards = new Awards();

  Community(Main m, int mode) {
    this.m = m;
    b = m.b;
    this.mode = mode;
    service = new XboxSocial(m);
  }

  String t(String s, String e) {
    return m.t(s, e);
  }

  boolean active() {
    return b.page == SOCIAL && m.community == this && m.socialMode == mode;
  }

  boolean full() {
    return mode == 6 || mode == 2 && m.stream == null;
  }

  boolean current(int ticket) {
    return active() && ticket == m.request && service.gen == m.account.generation;
  }

  void show() {
    m.request++;
    m.community = this;
    m.socialMode = mode;
    m.hub.tabs = false;
    m.hub.guideTab = mode == 1 ? 1 : mode == 2 ? 0 : mode == 6 ? 3 : 2;
    b.go(SOCIAL);
  }

  void enter() {
    fromProfile = b.page == SOCIAL && m.socialMode == 0 && m.stream == null;
    if (mode == 2) {
      String id = m.stream == null ? m.hub.achievementId : b.detail.xid;
      awards.titleId = id;
      awards.name = m.stream == null ? m.hub.achievementName : b.detail.title;
      for (PlayerCard.Progress p : m.hub.player.titles)
        if (p.id.equals(id)) {
          awards.tile = p.image;
          break;
        }
      for (Store.Game g : m.store.games.values())
        if (!id.isEmpty() && id.equals(g.xid)) {
          awards.hero = g.hero;
          awards.tile = g.tile;
          break;
        }
    }
    show();
    load();
  }

  void child(Community next) {
    next.prev = this;
    next.show();
    next.load();
  }

  void back() {
    if (prev != null) {
      prev.show();
      if (prev.loading || prev.requests || prev.mode == 4 || mode == 4 && prev.mode == 3)
        prev.load();
      return;
    }
    ++m.request;
    m.community = null;
    if (m.stream != null) m.guide();
    else if (fromProfile) {
      int x = m.hub.profileCol, y = m.hub.profileRow;
      m.social(0);
      m.hub.profileCol = x;
      m.hub.profileRow = y;
    } else m.browse(HOME);
  }

  void profile(Row r) {
    if (r.person.id.isEmpty()) return;
    if (prev != null && prev.mode == 6 && prev.target.person.id.equals(r.person.id)) {
      back();
      return;
    }
    Community p = new Community(m, 6);
    p.target = r;
    child(p);
  }

  void thread(Row r) {
    if (prev != null && prev.mode == 4 && prev.target.person.id.equals(r.person.id)) {
      back();
      return;
    }
    Community p = new Community(m, 4);
    p.target = r;
    child(p);
  }

  void game(PlayerCard.Progress item) {
    Community p = new Community(m, 2);
    p.awards.owner = target.person.id;
    p.awards.name = item.title;
    p.awards.tile = item.image;
    p.awards.titleId = item.id;
    if (item.game != null) p.awards.hero = item.game.hero;
    child(p);
  }

  interface Work {
    Runnable run() throws Exception;
  }

  void async(Work work) {
    int token = ++m.request;
    loading = true;
    error = "";
    b.invalidate();
    m.io.execute(
        () -> {
          try {
            service.check();
            Runnable result = work.run();
            m.post(
                () -> {
                  if (current(token)) {
                    loading = false;
                    result.run();
                    b.invalidate();
                    if (mode == 4) refreshLater(token);
                  }
                });
          } catch (Exception e) {
            m.post(
                () -> {
                  if (current(token)) {
                    loading = false;
                    error = t("Indisponível • ", "Unavailable • ") + Net.error(e);
                    b.invalidate();
                  }
                });
          }
        });
  }

  void refreshLater(int token) {
    m.h.postDelayed(
        () -> {
          if (!current(token)) return;
          if (m.visible && index != 1 && !sending) load();
          else refreshLater(token);
        },
        18000);
  }

  boolean friendTabs, requests;
  FriendRequests invitations = new FriendRequests();
  int badge = -1;

  boolean sections() {
    return mode == 1 && !compose;
  }

  int pending() {
    return requests ? invitations.invalid[0] ? -1 : invitations.lists.get(0).size() : badge;
  }

  void badge(int token) {
    m.io.execute(
        () -> {
          FriendRequests data = new FriendRequests();
          try {
            data.load(service, 0);
          } catch (Exception ignored) {
            return;
          }
          m.post(
              () -> {
                if (current(token)) {
                  badge = data.invalid[0] ? -1 : data.lists.get(0).size();
                  b.invalidate();
                }
              });
        });
  }

  void fetchRequests(boolean recentOnly) {
    FriendRequests data = new FriendRequests();
    System.arraycopy(invitations.folded, 0, data.folded, 0, 4);
    async(
        () -> {
          if (recentOnly) data.load(service, 3);
          else for (int i = 0; i < (data.folded[3] ? 3 : 4); i++) data.load(service, i);
          return () -> {
            if (recentOnly) {
              invitations.lists.set(3, data.lists.get(3));
              invitations.invalid[3] = data.invalid[3];
              invitations.recentLoaded = data.recentLoaded;
            } else invitations = data;
            invitations.rebuild();
            index = Math.min(index, invitations.items.size());
            col = 0;
          };
        });
  }

  void selectTab(boolean next) {
    if (sending || requests == next) return;
    requests = next;
    index = col = 0;
    friendTabs = true;
    if (!requests) {
      rows.clear();
      unread = 0;
    }
    load();
  }

  String requestAction(FriendRequests.Item item, int button) {
    if (button == 0) return t("Ver perfil", "View profile");
    switch (item.group) {
      case 0:
        return button == 1 ? t("Aceitar", "Accept") : t("Recusar", "Decline");
      case 1:
        return t("Cancelar solicitação", "Cancel request");
      default:
        return button == 1 ? t("Adicionar amigo", "Add friend") : t("Dispensar", "Dismiss");
    }
  }

  void invitationKey(int dx, int dy, boolean ok) {
    if (sending) return;
    if (friendTabs) {
      if (dx != 0) selectTab(dx > 0);
      if (dy < 0) {
        friendTabs = false;
        col = 0;
      }
      if (dy > 0 || ok) {
        if (!requests && rows.size() > 0 || requests && invitations.items.size() > 0) {
          friendTabs = false;
          index = 1;
          col = 0;
        }
      }
      return;
    }
    if (dy != 0) {
      index = Math.max(0, Math.min(invitations.items.size(), index + dy));
      col = 0;
      if (index == 0) {
        friendTabs = true;
        return;
      }
    }
    if (index == 0 || index > invitations.items.size()) return;
    FriendRequests.Item item = invitations.items.get(index - 1);
    col = Math.max(0, Math.min(item.max(), col + dx));
    if (!ok || loading) return;
    int group = item.group;
    if (item.person == null) {
      if (invitations.invalid[group]) {
        fetchRequests(group == 3);
        return;
      }
      invitations.folded[group] = !invitations.folded[group];
      if (group == 3 && !invitations.folded[group] && !invitations.recentLoaded)
        fetchRequests(true);
      else invitations.rebuild();
    } else if (col == 0) profile(new Row(item.person));
    else {
      int action =
          group == 1 || group == 0 && col == 2
              ? XboxSocial.REMOVE
              : col == 2 ? XboxSocial.DISMISS : XboxSocial.ADD;
      change(item.person, action, requestAction(item, col));
    }
  }

  void load() {
    if (!m.account.saved()) {
      loading = false;
      error = t("Entre para continuar", "Sign in to continue");
      b.invalidate();
      return;
    }
    if (mode == 1 || mode == 3) {
      if (requests) {
        fetchRequests(false);
        return;
      }
      final String term = query;
      async(
          () -> {
            Map<String, Person> persons = new LinkedHashMap<>();
            ArrayList<Row> out = new ArrayList<>();
            String note = "";
            if (mode == 1) {
              try {
                persons.putAll(service.friends());
              } catch (Exception e) {
                if (term.isEmpty()) note = t("Amigos indisponíveis", "Friends unavailable");
              }
            }
            if (term.isEmpty() && !compose) {
              try {
                for (Row r : service.inbox(new LinkedHashMap<>(persons)))
                  if (mode == 3 || r.unread) out.add(r);
              } catch (Exception e) {
                if (mode == 3) throw e;
                note = t("Mensagens indisponíveis", "Inbox unavailable");
              }
            }
            int count = mode == 1 ? out.size() : 0;
            if (mode == 1) {
              List<Person> list =
                  term.isEmpty()
                      ? new ArrayList<>(persons.values())
                      : service.search(term, persons);
              list.sort(Comparator.comparingInt(p -> p.fav ? 0 : p.online ? 1 : 2));
              for (Person p : list) if (!p.id.equals(m.account.xid)) out.add(new Row(p));
            }
            String issue = note;
            return () -> {
              rows = out;
              unread = count;
              error = issue;
              index = Math.min(index, rows.size());
            };
          });
      if (sections()) badge(m.request);
    } else if (mode == 6) {
      async(
          () -> {
            Person user = service.detail(target.person);
            PlayerCard p = null;
            try {
              p = service.titles(user.id);
            } catch (Exception ignored) {
            }
            PlayerCard data = p;
            return () -> {
              target.person = user;
              if (data != null) card = data;
              else
                error =
                    t(
                        "Conquistas indisponíveis ou privadas",
                        "Achievements unavailable or private");
            };
          });
    } else if (mode == 4) {
      async(
          () -> {
            Person p = target.person;
            if (!p.id.isEmpty() && (p.state.isEmpty() || p.photo.isEmpty())) p = service.detail(p);
            Person user = p;
            List<Bubble> msgs;
            try {
              msgs = service.messages(target);
            } catch (Net.Failure e) {
              if (target.conversation.isEmpty() && e.status == 404) msgs = new ArrayList<>();
              else throw e;
            }
            List<Bubble> result = msgs;
            return () -> {
              target.person = user;
              chat = result;
              offset = 0;
            };
          });
    } else if (mode == 2) {
      Awards a = new Awards();
      a.name = awards.name;
      a.titleId = awards.titleId;
      a.owner = awards.owner;
      a.tile = awards.tile;
      a.hero = awards.hero;
      async(
          () -> {
            service.load(a);
            return () -> {
              awards = a;
              index = 0;
            };
          });
    }
  }

  void relation(int action, String label) {
    change(target.person, action, label);
  }

  void change(Person p, int action, String label) {
    if (loading || sending || action == 0 && (p.friend || p.requested)) return;
    m.confirm(
        label + " • " + p.label() + "?",
        () -> {
          if (!active() || sending) return;
          sending = true;
          int gen = m.account.generation;
          m.io.execute(
              () -> {
                try {
                  service.update(p, action);
                  m.post(
                      () -> {
                        if (gen != m.account.generation) return;
                        sending = false;
                        if (action == 0) {
                          p.friend = p.incoming;
                          p.requested = !p.friend;
                          p.incoming = false;
                        }
                        if (action == 1) p.fav = !p.fav;
                        if (action == 2) {
                          p.friend = false;
                          p.fav = false;
                        }
                        if (active()) {
                          m.toast(t("Alteração confirmada", "Change confirmed"));
                          if (requests) {
                            invitations.remove(p.id);
                            col = 0;
                            index = Math.min(index, invitations.items.size());
                            if (action == XboxSocial.ADD && p.requested) {
                              invitations.lists.get(1).add(0, p);
                              invitations.rebuild();
                            }
                          }
                          if (prev != null && prev.mode == 1) prev.loading = true;
                        }
                        b.invalidate();
                      });
                } catch (Exception e) {
                  m.post(
                      () -> {
                        sending = false;
                        if (active())
                          m.toast(t("Falha na solicitação • ", "Request failed • ") + Net.error(e));
                        b.invalidate();
                      });
                }
              });
        });
  }

  String addLabel() {
    return target.person.incoming
        ? t("Aceitar convite", "Accept request")
        : t("Adicionar amigo", "Add friend");
  }

  void more() {
    String[] options = {
      target.person.fav
          ? t("Remover dos favoritos", "Unfavorite")
          : t("Adicionar aos favoritos", "Favorite"),
      t("Remover amigo", "Remove friend")
    };
    new AlertDialog.Builder(m)
        .setTitle(target.person.label())
        .setItems(options, (d, i) -> relation(i + 1, options[i]))
        .show();
  }

  void key(int dx, int dy, boolean ok) {
    if (m.hub.tabs) {
      if (dx != 0) b.col = Math.floorMod(b.col + dx, 5);
      if (dy > 0) m.hub.tabs = false;
      if (ok) m.hub.tab(b.col);
      return;
    }
    if (sections()) {
      if (sending) return;
      if (friendTabs || requests && index > 0) {
        invitationKey(dx, dy, ok);
        return;
      }
      if (index == 0 && dy > 0 || index == 1 && dy < 0) {
        friendTabs = true;
        index = col = 0;
        return;
      }
    }
    if (index == 0 && dy < 0) {
      if (full()) back();
      else {
        m.hub.tabs = true;
        b.col = m.hub.guideTab;
      }
      return;
    }
    if (mode == 1 || mode == 3) {
      index = Math.max(0, Math.min(rows.size(), index + dy));
      if (index > 0) col = 0;
      if (dx != 0) {
        if (index == 0) col = 1 - col;
        else if (mode == 1 && !compose && dx > 0) m.social(3);
        else if (mode == 3 && dx < 0) m.social(1);
        else if (dx < 0) back();
        return;
      }
      if (!ok) return;
      if (index == 0) {
        if (col == 1) {
          load();
          return;
        }
        if (mode == 3) {
          Community p = new Community(m, 1);
          p.compose = true;
          child(p);
          return;
        }
        m.input(
            t("Pesquisar ou adicionar amigos", "Find or add friends"),
            query,
            36,
            s -> {
              if (s != null && active()) {
                requests = false;
                rows.clear();
                unread = 0;
                query = s.trim();
                index = 0;
                load();
              }
            });
      } else {
        Row r = rows.get(index - 1);
        if (compose || mode == 3 || index <= unread) thread(r);
        else profile(r);
      }
    } else if (mode == 6) {
      index = Math.max(0, Math.min((card.titles.size() + 2) / 3, index + dy));
      int max =
          index == 0
              ? (target.person.requested ? 1 : 2)
              : Math.min(2, card.titles.size() - 1 - (index - 1) * 3);
      col = Math.max(0, Math.min(max, col + dx));
      if (!ok) return;
      if (index > 0) game(card.titles.get((index - 1) * 3 + col));
      else if (col == 0) thread(target);
      else if (col == 1) back();
      else if (target.person.friend) more();
      else relation(0, addLabel());
    } else if (mode == 4) {
      boolean direct = !target.person.id.isEmpty();
      if (index == 0 && dx != 0) col = Math.floorMod(col + dx, direct ? 3 : 2);
      if (index == 1 && dy < 0 && offset + 1 < chat.size()) offset++;
      else if (index == 1 && dy > 0 && offset > 0) offset--;
      else index = Math.max(0, Math.min(2, index + dy));
      if (index == 1 && chat.isEmpty()) index = dy < 0 ? 0 : 2;
      if (!ok) return;
      if (index == 0) {
        if (col == 0) back();
        else if (col == 1 && direct) profile(target);
        else load();
      } else if (index == 2 && direct) {
        m.peer = target.person.id;
        m.peerName = target.person.label();
        m.chatAction();
      } else if (index == 1 && !chat.isEmpty()) {
        Bubble bubble = chat.get(chat.size() - 1 - offset);
        new AlertDialog.Builder(m)
            .setTitle(bubble.own ? t("Você", "You") : target.person.label())
            .setMessage(bubble.text)
            .setPositiveButton("OK", null)
            .show();
      } else load();
    } else medalKey(dx, dy, ok);
  }

  String[] orders() {
    return new String[] {
      t("Padrão", "Default"),
      t("Progresso", "Progress"),
      "Gamerscore",
      t("Raridade", "Rarity"),
      t("Alfabético", "Alphabetical")
    };
  }

  String[] filters() {
    return new String[] {
      t("Tudo", "All"),
      t("Desbloqueado", "Unlocked"),
      t("Bloqueado", "Locked"),
      t("Rara", "Rare"),
      t("Comum", "Common"),
      "Mythic",
      t("Em progresso", "In progress"),
      t("Não iniciado", "Not started")
    };
  }

  void medalKey(int dx, int dy, boolean ok) {
    Awards a = awards;
    index = Math.max(0, Math.min(a.shown.size(), index + dy));
    if (index == 0) col = Math.max(0, Math.min(3, col + dx));
    if (!ok) return;
    if (index > 0) {
      Medal v = a.shown.get(index - 1);
      new AlertDialog.Builder(m)
          .setTitle(v.name)
          .setMessage(
              v.desc
                  + "\n\n"
                  + v.rarityText(m.en)
                  + (v.points >= 0 && !v.secret ? "     G " + v.points : ""))
          .setPositiveButton("OK", null)
          .show();
      return;
    }
    if (col == 2 && !full() || col == 3 && full()) {
      back();
      return;
    }
    if (col == 3 && !full()) {
      m.resumePlay();
      return;
    }
    if (loading) return;
    if (!error.isEmpty()) {
      load();
      return;
    }
    if (col == 2)
      m.input(
          t("Pesquisar conquistas", "Search achievements"),
          a.query,
          80,
          s -> {
            if (s != null) {
              a.query = s.trim();
              a.apply();
              b.invalidate();
            }
          });
    else {
      boolean sort = col == 1;
      new AlertDialog.Builder(m)
          .setTitle(
              sort ? t("Classificar as conquistas", "Sort achievements") : t("Filtros", "Filters"))
          .setSingleChoiceItems(
              sort ? orders() : filters(),
              sort ? a.order : a.filter,
              (dialog, i) -> {
                if (sort) a.order = i;
                else a.filter = i;
                a.apply();
                dialog.dismiss();
                b.invalidate();
              })
          .show();
    }
  }
}
