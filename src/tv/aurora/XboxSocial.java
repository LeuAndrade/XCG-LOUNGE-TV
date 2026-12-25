package tv.aurora;

import static tv.aurora.Net.*;
import static tv.aurora.SocialData.*;

import java.util.*;
import org.json.*;

final class XboxSocial {
  final Main m;
  final Account a;
  final int gen;
  static final String PEOPLE = "peoplehub.xboxlive.com/users/me/people/",
      DETAILS = "/decoration/detail,preferredColor,presenceDetail";

  XboxSocial(Main m) {
    this.m = m;
    a = m.account;
    gen = a.generation;
  }

  void check() throws Exception {
    if (gen != a.generation || !m.alive) throw new InterruptedException();
  }

  JSONObject get(String path, int v) throws Exception {
    check();
    return a.social(path, v);
  }

  static LinkedHashMap<String, Person> people(JSONObject o) {
    LinkedHashMap<String, Person> map = new LinkedHashMap<>();
    JSONArray list = arr(o, "people");
    for (int i = 0; i < list.length(); i++) {
      JSONObject j = list.optJSONObject(i);
      if (j == null) continue;
      Person p = new Person(j);
      if (p.id.matches("[0-9]+")) map.put(p.id, p);
    }
    return map;
  }

  Map<String, Person> friends() throws Exception {
    try {
      Map<String, Person> users =
          people(get(PEOPLE + "friends" + DETAILS + ",multiplayerSummary", 7));
      for (Person p : users.values()) p.friend = true;
      return users;
    } catch (Exception e) {
      return people(get(PEOPLE + "social/decoration/presenceDetail,detail", 3));
    }
  }

  Person detail(Person old) {
    String id = old.id;
    if (!id.matches("[0-9]+")) return old;
    Person p = null;
    try {
      p = people(get(PEOPLE + "xuids(" + id + ")" + DETAILS, 7)).get(id);
    } catch (Exception ignored) {
    }
    if (p == null) p = new Person(obj("xuid", id));
    p.merge(old);
    if (p.photo.isEmpty() || p.tag.isEmpty() || p.score.isEmpty()) {
      try {
        p.merge(lookup("xuid(" + id + ")"));
      } catch (Exception ignored) {
      }
    }
    return p;
  }

  Person lookup(String ref) throws Exception {
    JSONObject data =
        get(
            "profile.xboxlive.com/users/"
                + ref
                + "/profile/settings?settings=Gamertag,Gamerscore,GameDisplayPicRaw",
            3);
    PlayerCard card = new PlayerCard();
    card.parse(data);
    Person p = new Person(data.getJSONArray("profileUsers").getJSONObject(0));
    p.tag = card.tag;
    p.score = card.score;
    p.photo = image(card.image);
    return p;
  }

  List<Person> search(String q, Map<String, Person> local) throws Exception {
    Map<String, Person> matches = new LinkedHashMap<>();
    for (Person p : local.values())
      if (Main.norm(p.label() + " " + p.name).contains(Main.norm(q))) matches.put(p.id, p);
    try {
      JSONArray list =
          get("usersearch.xboxlive.com/suggest?q=" + enc(q), 1).getJSONArray("results");
      for (int i = 0; i < list.length(); i++) {
        JSONObject item = list.getJSONObject(i);
        Person p = new Person(item.has("result") ? item.getJSONObject("result") : item);
        if (p.id.matches("[0-9]+") && !a.xid.equals(p.id)) {
          p.merge(local.get(p.id));
          matches.put(p.id, p);
        }
      }
    } catch (Exception ignored) {
    }
    if (matches.isEmpty()) {
      try {
        Person p = lookup("gt(" + enc(q).replace("+", "%20") + ")");
        if (p.id.matches("[0-9]+") && !a.xid.equals(p.id)) matches.put(p.id, p);
      } catch (Net.Failure e) {
        if (e.status != 404) throw e;
      }
    }
    return new ArrayList<>(matches.values());
  }

  static final int ADD = 0, FAVORITE = 1, REMOVE = 2, DISMISS = 3;

  static String relationUrl(String me, Person p, int action) {
    if (!me.matches("[0-9]+") || !p.id.matches("[0-9]+") || p.id.equals(me))
      throw new IllegalArgumentException();
    String users = "https://social.xboxlive.com/users/";
    if (action == DISMISS) return users + "me/suggestions/xuid(" + p.id + ")";
    String path = users + "xuid(" + me + ")/people/";
    if (action == FAVORITE) return path + "favorites/xuids?method=" + (p.fav ? "remove" : "add");
    if (action != ADD && action != REMOVE) throw new IllegalArgumentException();
    return path
        + "friends/v2/xuid("
        + p.id
        + ")"
        + (action == REMOVE ? "?deleteRelationships=friends" : "");
  }

  static String verb(int action) {
    return action == ADD ? "PUT" : action == FAVORITE ? "POST" : "DELETE";
  }

  void update(Person p, int action) throws Exception {
    check();
    a.renew();
    check();
    http(
        relationUrl(a.xid, p, action),
        verb(action),
        action == FAVORITE ? obj("xuids", new JSONArray().put(p.id)) : null,
        "Authorization",
        a.web,
        "x-xbl-contract-version",
        "3",
        "Accept",
        "application/json");
  }

  List<Row> parseInbox(JSONObject data, Map<String, Person> names, String me) throws Exception {
    JSONArray list =
        (data.has("primary") ? data.getJSONObject("primary") : data).getJSONArray("conversations");
    List<Row> rows = new ArrayList<>();
    for (int i = 0; i < list.length(); i++) {
      JSONObject v = list.getJSONObject(i), last = sub(v, "lastMessage");
      JSONArray participants = arr(v, "participants");
      Set<String> others = new LinkedHashSet<>();
      for (int j = 0; j < participants.length(); j++) {
        JSONObject entry = participants.optJSONObject(j);
        String id = entry == null ? participants.optString(j, "") : first(entry, "xuid", "id");
        if (id.matches("[0-9]+") && !id.equals(me)) others.add(id);
      }
      String sender = first(last, "sender", "senderXuid");
      if (others.isEmpty() && sender.matches("[0-9]+") && !sender.equals(me)) others.add(sender);
      String id =
          others.size() == 1 && !first(v, "conversationType").equalsIgnoreCase("group")
              ? others.iterator().next()
              : "";
      Person user = names.get(id);
      if (user == null) {
        user =
            new Person(
                obj(
                    "xuid",
                    id,
                    "gamertag",
                    first(v, "name", "displayName"),
                    "displayPicRaw",
                    first(v, "displayPicRaw", "imageUrl")));
        if (user.label().isEmpty()) user.tag = m.t("Conversa em grupo", "Group chat");
      }
      Row r = new Row(user);
      r.conversation = first(v, "conversationId", "id");
      r.stamp = time(first(last, "timestamp", "sent"));
      if (r.stamp == 0) r.stamp = time(first(v, "timestamp", "lastUpdated"));
      r.unread = !v.optBoolean("isRead", true) || v.optInt("unreadCount", 0) > 0;
      if (last.length() > 0)
        r.preview = (sender.equals(me) ? m.t("Você • ", "You • ") : "") + m.readMessage(last);
      rows.add(r);
    }
    rows.sort((x, y) -> Long.compare(y.stamp, x.stamp));
    return rows;
  }

  void hydrate(Map<String, Person> users, List<String> ids) {
    for (int k = 0; k < ids.size(); k += 50) {
      List<String> batch = ids.subList(k, Math.min(k + 50, ids.size()));
      try {
        check();
        a.renew();
        check();
        JSONObject data =
            new JSONObject(
                http(
                    "https://" + PEOPLE + "batch" + DETAILS,
                    "POST",
                    obj("xuids", new JSONArray(batch)),
                    "Authorization",
                    a.web,
                    "x-xbl-contract-version",
                    "7"));
        for (Person p : people(data).values()) {
          p.merge(users.get(p.id));
          users.put(p.id, p);
        }
      } catch (Exception ignored) {
        break;
      }
    }
  }

  List<Row> inbox(Map<String, Person> users) throws Exception {
    List<Row> rows;
    try {
      rows = parseInbox(get(Main.CHAT + "inbox?maxItems=100", 1), users, a.xid);
    } catch (Exception e) {
      rows = parseInbox(get(Main.CHAT + "inbox/primary", 2), users, a.xid);
    }
    List<String> need = new ArrayList<>();
    for (Row r : rows)
      if (!r.person.id.isEmpty() && (r.person.photo.isEmpty() || r.person.tag.isEmpty()))
        need.add(r.person.id);
    hydrate(users, need);
    int retry = 3;
    for (Row r : rows) {
      Person p = users.get(r.person.id);
      if (p != null) {
        p.merge(r.person);
        r.person = p;
      }
      if (!r.person.id.isEmpty() && r.person.photo.isEmpty() && retry-- > 0)
        r.person = detail(r.person);
    }
    return rows;
  }

  List<Bubble> messages(Row r) throws Exception {
    String id = r.person.id;
    String path = id.matches("[0-9]+") ? "users/xuid(" + id + ")" : enc(r.conversation);
    if (path.isEmpty()) throw new IllegalArgumentException();
    JSONArray list =
        get(Main.CHAT + "conversations/" + path + "?maxItems=60", 1).getJSONArray("messages");
    List<Bubble> out = new ArrayList<>();
    for (int i = list.length() - 1; i >= 0; i--) {
      JSONObject v = list.getJSONObject(i);
      out.add(
          new Bubble(
              m.readMessage(v),
              first(v, "sender", "senderXuid"),
              a.xid,
              time(first(v, "timestamp", "sent"))));
    }
    out.sort(Comparator.comparingLong(x -> x.stamp));
    return out;
  }

  PlayerCard titles(String id) throws Exception {
    PlayerCard data = new PlayerCard();
    data.history(
        get(
            "titlehub.xboxlive.com/users/xuid("
                + id
                + ")/titles/titleHistory/decoration/achievement,image?maxItems=100",
            2),
        m.store);
    return data;
  }

  void load(Awards awards) throws Exception {
    check();
    a.renew();
    check();
    String id = awards.owner.isEmpty() ? a.xid : awards.owner;
    if (!id.matches("[0-9]+") || !awards.titleId.matches("[0-9]+"))
      throw new java.io.IOException(m.t("Título indisponível", "Title unavailable"));
    String url =
        "achievements.xboxlive.com/users/xuid("
            + id
            + ")/achievements?titleId="
            + awards.titleId
            + "&maxItems=100";
    String next = "";
    int contract = 6;
    HashSet<String> used = new HashSet<>();
    do {
      String path = url + (next.isEmpty() ? "" : "&continuationToken=" + enc(next));
      JSONObject data;
      try {
        data = get(path, contract);
      } catch (Net.Failure failure) {
        if (!next.isEmpty() || failure.status != 400 && failure.status != 404) throw failure;
        contract = 2;
        data = get(path, contract);
      }
      awards.groups(data);
      JSONArray list = data.getJSONArray("achievements");
      for (int i = 0; i < list.length(); i++)
        awards.all.add(new Medal(list.getJSONObject(i), m.en));
      next = first(sub(data, "pagingInfo"), "continuationToken");
    } while (!next.isEmpty() && used.add(next) && used.size() < 40);
    awards.complete = next.isEmpty();
    awards.apply();
  }
}
