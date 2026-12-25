package tv.aurora;

import java.io.*;
import java.util.*;
import org.json.*;

// UI language is independent of the store market and account region.
final class Languages {
  static final String[] codes = {
    "auto", "pt", "en", "es", "fr", "de", "it", "tr", "ru", "ar", "hi", "zh", "ja", "ko"
  };
  static final String[] names = {
    "",
    "Português (Brasil)",
    "English",
    "Español",
    "Français",
    "Deutsch",
    "Italiano",
    "Türkçe",
    "Русский",
    "العربية",
    "हिन्दी",
    "中文（简体）",
    "日本語",
    "한국어"
  };
  static final String[] tags = {
    "", "pt-BR", "en-US", "es-ES", "fr-FR", "de-DE", "it-IT", "tr-TR", "ru-RU", "ar-SA", "hi-IN",
    "zh-CN", "ja-JP", "ko-KR"
  };

  static int index(String choice) {
    return Math.max(0, Arrays.asList(codes).indexOf(choice));
  }

  static int resolve(String choice, Locale... system) {
    int picked = index(choice);
    if (picked != 0) return picked;
    for (Locale locale : system) {
      int j = index(locale.getLanguage());
      if (j != 0) return j;
    }
    return 2;
  }

  static volatile Languages current = new Languages(1, null);
  final int id;
  final JSONObject dict;

  Languages(int id, JSONObject words) {
    this.id = id;
    dict = words;
  }

  String text(String pt, String english) {
    if (id == 1) return pt;
    if (dict == null) return english;
    String key = english.trim();
    if (key.isEmpty()) return english;
    int at = english.indexOf(key);
    return english.substring(0, at)
        + dict.optString(key, key)
        + english.substring(at + key.length());
  }

  static String local(String english) {
    return current.text(english, english);
  }

  static String locale(boolean foreign) {
    return foreign ? (current.id == 1 ? "en-US" : tags[current.id]) : "pt-BR";
  }

  static String feed(String name) {
    String[] pt = {
      "Streaming gratuito com anúncios",
      "Todos os jogos",
      "Mais populares na nuvem",
      "Adicionados recentemente",
      "Faça streaming dos seus próprios jogos",
      "Saindo de cena em breve",
      "Jogar com toque"
    };
    String[] en = {
      "Free streaming with ads",
      "All games",
      "Most popular on cloud",
      "Recently added",
      "Stream your own games",
      "Leaving soon",
      "Play with touch"
    };
    for (int i = 0; i < pt.length; i++)
      if (name.equals(pt[i]) || name.equalsIgnoreCase(en[i])) return current.text(pt[i], en[i]);
    return name;
  }
}
