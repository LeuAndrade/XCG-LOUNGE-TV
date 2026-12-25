package tv.aurora;

import static tv.aurora.Net.*;

import java.time.*;
import java.util.*;
import org.json.*;

final class SocialData {
  static String first(JSONObject o, String... keys) {
    if (o != null)
      for (String k : keys) {
        String x = val(o, k).trim();
        if (!x.isEmpty() && !x.equals("null")) return x;
      }
    return "";
  }

  static String image(String u) {
    if (u == null) return "";
    u = u.trim().replace("&amp;", "&");
    if (u.startsWith("//")) u = "https:" + u;
    if (u.startsWith("http://")) u = "https://" + u.substring(7);
    return u.startsWith("https://")
        ? u.replace("https://images-eds.xboxlive.com/", "https://images-eds-ssl.xboxlive.com/")
        : "";
  }

  static long time(String x) {
    try {
      return Instant.parse(x).toEpochMilli();
    } catch (Exception bad) {
      try {
        return OffsetDateTime.parse(x).toInstant().toEpochMilli();
      } catch (Exception e) {
        return 0;
      }
    }
  }

  static String ago(long stamp, boolean en) {
    if (stamp <= 0) return "";
    long d = Math.max(0, (System.currentTimeMillis() - stamp) / 60000);
    if (d == 0) return en ? Languages.local("now") : "agora";
    return d < 60
        ? d + " min"
        : d < 1440 ? (d / 60) + " h" : (d / 1440) + (en ? " d" : d / 1440 == 1 ? " dia" : " dias");
  }

  static class Person {
    String id, tag, name, photo, score, state, activity;
    long seen;
    boolean friend, requested, incoming, fav, online;
    int friends;

    Person(JSONObject v) {
      JSONObject d = sub(v, "detail");
      id = first(v, "xuid", "id");
      tag = first(v, "uniqueModernGamertag", "gamertag", "modernGamertag", "displayName");
      name = first(v, "realName");
      if (name.equalsIgnoreCase(tag)) name = "";
      photo =
          image(
              first(
                  v,
                  "displayPicRaw",
                  "displayPicUri",
                  "gameDisplayPicRaw",
                  "gamerpic",
                  "displayPic"));
      score = first(v, "gamerScore", "gamerscore");
      state = first(v, "presenceState", "state");
      online = "Online".equalsIgnoreCase(state);
      activity = first(v, "presenceText");
      if (activity.equalsIgnoreCase(state) || activity.equalsIgnoreCase("Offline")) activity = "";
      if (activity.isEmpty()) activity = first(sub(v, "titlePresence"), "titleName", "TitleName");
      if (activity.isEmpty())
        activity =
            first(
                arr(v, "presenceDetails").optJSONObject(0),
                "RichPresenceText",
                "richPresenceText",
                "PresenceText",
                "presenceText");
      seen = time(first(v, "lastSeenDateTimeUtc", "lastSeenDateTime"));
      friend = v.optBoolean("isFriend", d.optBoolean("isFriend"));
      requested = v.optBoolean("isFriendRequestSent", d.optBoolean("isFriendRequestSent"));
      incoming = v.optBoolean("isFriendRequestReceived", d.optBoolean("isFriendRequestReceived"));
      fav = v.optBoolean("isFavorite");
      friends = d.optInt("friendCount", -1);
    }

    String label() {
      return tag.isEmpty() ? id : tag;
    }

    String status(boolean en) {
      String text =
          online
              ? Languages.local("Online")
              : seen > 0
                  ? (en
                      ? Languages.local("Last seen") + " · " + ago(seen, true)
                      : "Visto pela última vez há " + ago(seen, false))
                  : state.isEmpty()
                      ? (en ? Languages.local("Presence unavailable") : "Presença indisponível")
                      : Languages.local(state);
      if (!online && seen > 0 && System.currentTimeMillis() - seen < 60000)
        text = en ? Languages.local("Last seen now") : "Visto agora";
      return activity.isEmpty() ? text : text + " · " + activity;
    }

    void merge(Person p) {
      if (p == null) return;
      if (photo.isEmpty()) photo = p.photo;
      if (tag.isEmpty()) tag = p.tag;
      if (score.isEmpty()) score = p.score;
      if (name.isEmpty()) name = p.name;
      if (seen == 0) seen = p.seen;
      if (state.isEmpty()) {
        state = p.state;
        online = p.online;
      }
      if (activity.isEmpty()) activity = p.activity;
      friend |= p.friend;
      requested |= p.requested;
      incoming |= p.incoming;
      fav |= p.fav;
      if (friends < 0) friends = p.friends;
    }
  }

  static class Row {
    Person person;
    String preview = "", conversation = "";
    long stamp;
    boolean unread;

    Row(Person p) {
      person = p;
    }
  }

  static class Bubble {
    String text;
    boolean own;
    long stamp;

    Bubble(String body, String from, String me, long time) {
      text = body;
      own = from.equals(me);
      stamp = time;
    }
  }

  static class Medal {
    String id, name, desc, pic = "", rarity;
    int points = -1, percent = -1;
    double rate = -1;
    boolean unlocked, secret, mythic, rare;

    Medal(JSONObject v, boolean en) {
      id = first(v, "id");
      unlocked =
          ("Achieved".equalsIgnoreCase(first(v, "progressState")) || v.optBoolean("unlocked"))
              && !v.optBoolean("isRevoked");
      secret = !unlocked && v.optBoolean("isSecret");
      name =
          secret
              ? (en ? Languages.local("Secret achievement") : "Conquista secreta")
              : first(v, "name");
      desc =
          secret
              ? (en
                  ? Languages.local("Unlock to reveal details")
                  : "Desbloqueie para ver os detalhes")
              : first(v, unlocked ? "description" : "lockedDescription", "description");
      if (!secret) pic = image(first(arr(v, "mediaAssets").optJSONObject(0), "url", "uri"));
      points = v.optInt("gamerscore", -1);
      JSONArray rewards = arr(v, "rewards");
      for (int i = 0; i < rewards.length(); i++) {
        JSONObject r = rewards.optJSONObject(i);
        if (r != null && "Gamerscore".equalsIgnoreCase(val(r, "type")))
          points = r.optInt("value", -1);
      }
      JSONObject r = sub(v, "rarity");
      rarity = first(r, "currentCategory", "category");
      rate = r.optDouble("currentPercentage", v.optDouble("rarityPercentage", -1));
      mythic = rarity.equalsIgnoreCase("mythic") || v.optBoolean("isMythic");
      rare = rarity.equalsIgnoreCase("rare") || mythic;
      JSONObject progression = sub(v, "progression");
      percent =
          unlocked
              ? 100
              : "NotStarted".equalsIgnoreCase(first(v, "progressState"))
                  ? 0
                  : progression.optInt("percentage", -1);
      JSONArray reqs = arr(progression, "requirements");
      double sum = 0;
      int count = 0;
      if (!unlocked)
        for (int i = 0; i < reqs.length(); i++) {
          JSONObject q = reqs.optJSONObject(i);
          if (q == null) continue;
          double target = q.optDouble("target", 0), now = q.optDouble("current", 0);
          if (target > 0) {
            sum +=
                "Minimum".equalsIgnoreCase(first(q, "operationType"))
                    ? (now <= target ? 100 : 0)
                    : Math.min(100, 100 * now / target);
            count++;
          }
        }
      if (count > 0) percent = (int) (sum / count);
      percent = v.optBoolean("isRevoked") ? 0 : Math.min(100, percent);
    }

    String rarityText(boolean en) {
      String text =
          mythic
              ? "Mythic"
              : rare
                  ? (en ? Languages.local("Rare") : "Rara")
                  : rarity.equalsIgnoreCase("common")
                      ? (en ? Languages.local("Common") : "Comum")
                      : rarity;
      return text
          + (rate >= 0
              ? "  " + String.format(en ? Locale.US : new Locale("pt", "BR"), "%.2f%%", rate)
              : "");
    }
  }

  static class Awards {
    ArrayList<Medal> all = new ArrayList<>(), shown = new ArrayList<>();
    int order, filter, earned, points, max, myths, wonMyths;
    boolean pointsKnown = true, complete;
    String query = "", name = "", tile = "", hero = "", titleId = "", owner = "", base = "";

    void groups(JSONObject v) {
      JSONArray data = arr(v, "completion");
      for (int i = 0; i < data.length(); i++) {
        JSONObject o = data.optJSONObject(i);
        if (o == null || !titleId.equals(first(o, "titleId"))) continue;
        JSONObject groups = sub(o, "groups");
        Iterator<String> keys = groups.keys();
        while (keys.hasNext()) {
          JSONObject g = sub(groups, keys.next());
          if ("BaseGame".equalsIgnoreCase(first(g, "groupType"))
              && g.has("unlockedAchievementIds")
              && g.has("achievementIds"))
            base =
                arr(g, "unlockedAchievementIds").length()
                    + " / "
                    + arr(g, "achievementIds").length();
        }
      }
    }

    void apply() {
      earned = points = max = myths = wonMyths = 0;
      pointsKnown = true;
      shown.clear();
      String q = Main.norm(query);
      for (Medal a : all) {
        if (a.unlocked) earned++;
        if (a.points < 0) pointsKnown = false;
        else {
          max += a.points;
          if (a.unlocked) points += a.points;
        }
        if (a.mythic) {
          myths++;
          if (a.unlocked) wonMyths++;
        }
        if (!Main.norm(a.name + " " + a.desc).contains(q)) continue;
        if (filter == 1 && !a.unlocked
            || filter == 2 && a.unlocked
            || filter == 3 && !a.rare
            || filter == 4 && !a.rarity.equalsIgnoreCase("common")
            || filter == 5 && !a.mythic
            || filter == 6 && (a.percent <= 0 || a.unlocked)
            || filter == 7 && a.percent != 0) continue;
        shown.add(a);
      }
      switch (order) {
        case 1:
          shown.sort((a, b) -> Integer.compare(b.percent, a.percent));
          break;
        case 2:
          shown.sort((a, b) -> Integer.compare(b.points, a.points));
          break;
        case 3:
          shown.sort(
              (a, b) -> Double.compare(a.rate < 0 ? 101 : a.rate, b.rate < 0 ? 101 : b.rate));
          break;
        case 4:
          shown.sort((a, b) -> Main.norm(a.name).compareTo(Main.norm(b.name)));
          break;
      }
    }

    String count() {
      return !complete ? "—" : earned + " / " + all.size();
    }

    String score() {
      return !complete || !pointsKnown ? "—" : points + " / " + max;
    }
  }
}
