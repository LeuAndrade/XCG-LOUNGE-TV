package tv.aurora;

import static tv.aurora.SocialData.*;

import java.util.*;
import org.json.*;

final class FriendRequests {
  static final int RECEIVE = 0, SENT = 1, SUGGEST = 2, RECENT = 3;
  static final String[] PATHS = {
    "friendrequests(received)", "friendrequests(sent)", "recommendations", "recentplayers"
  };

  static String path(int section) {
    return XboxSocial.PEOPLE + PATHS[section] + "/decoration/detail,preferredColor";
  }

  static class Item {
    final int group;
    final Person person;

    Item(int g, Person p) {
      group = g;
      person = p;
    }

    int max() {
      return person == null ? 0 : group == SENT || group == RECENT ? 1 : 2;
    }
  }

  final List<List<Person>> lists =
      Arrays.asList(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
  final boolean[] invalid = new boolean[4], folded = {false, false, false, true};
  final List<Item> items = new ArrayList<>();
  boolean recentLoaded;

  void ingest(int group, JSONObject response, String me) throws Exception {
    response.getJSONArray("people");
    List<Person> list = lists.get(group);
    list.clear();
    for (Person p : XboxSocial.people(response).values()) {
      if (p.id.equals(me) || p.friend) continue;
      if (group == RECEIVE) {
        p.incoming = true;
        p.requested = false;
      }
      if (group == SENT) {
        p.requested = true;
        p.incoming = false;
      }
      if (group >= SUGGEST && (p.incoming || p.requested)) continue;
      list.add(p);
    }
    invalid[group] = false;
    if (group == RECENT) recentLoaded = true;
  }

  void rebuild() {
    items.clear();
    Set<String> ids = new HashSet<>();
    for (int g = 0; g <= SUGGEST; g++) {
      items.add(new Item(g, null));
      if (g == SUGGEST && !folded[g]) {
        items.add(new Item(RECENT, null));
        if (!folded[RECENT])
          for (Person p : lists.get(RECENT))
            if (!ids.contains(p.id)) items.add(new Item(RECENT, p));
      }
      for (Person p : lists.get(g)) if (ids.add(p.id) && !folded[g]) items.add(new Item(g, p));
    }
  }

  void load(XboxSocial service, int group) throws Exception {
    service.check();
    try {
      ingest(group, service.get(path(group), 7), service.a.xid);
    } catch (Exception e) {
      service.check();
      invalid[group] = true;
    }
  }

  void remove(String id) {
    for (List<Person> list : lists) list.removeIf(p -> p.id.equals(id));
    rebuild();
  }
}
