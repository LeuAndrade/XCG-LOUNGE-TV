package tv.aurora;

import static tv.aurora.Net.*;

import android.app.Activity;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;
import org.webrtc.*;

final class Stream implements Session.View, Wire.Link, PeerConnection.Observer {
  interface Screen {
    void playing();

    void progress(String phase, int position, int estimate);

    void problem(String error);

    void keyboard(String title, String initial, int max);

    void stats(String s);
  }

  final Screen ui;
  final Wire wire;
  final Session session;
  final Activity a;
  final Handler h = new Handler(Looper.getMainLooper());
  final int mode;
  final boolean web;
  final String titleId;
  volatile boolean closed, statsOn;
  boolean remote, complete, iceSent, configured, pageReady;
  final AtomicBoolean seen = new AtomicBoolean();
  volatile PeerConnection pc;
  PeerConnectionFactory factory;
  EglBase egl;
  Decoders decoders;
  SurfaceViewRenderer renderer;
  SurfaceView direct;
  WebView browser;
  final HashMap<String, DataChannel> channels = new HashMap<>();
  final JSONArray locals = new JSONArray();
  long lastBytes, lastTime;
  int added, attempts;
  boolean linked, channelsReady, negotiating;
  volatile boolean track;
  volatile String phase = "SDP";
  volatile long received, decoded;
  final Set<String> bound = Collections.synchronizedSet(new HashSet<>());

  void step(String code, String pt, String en) {
    if (closed || seen.get()) return;
    phase = code;
    ui.progress("@" + (session.en ? en : pt), -1, -1);
  }

  void channelsOpen() {
    if (channelsReady || closed) return;
    if (!web)
      for (String k : new String[] {"input", "control", "message"}) {
        DataChannel d = channels.get(k);
        if (d == null || d.state() != DataChannel.State.OPEN) return;
      }
    channelsReady = true;
    step("ACK", "Confirmando o canal de controle…", "Confirming control channel…");
    wire.open();
    attempts++;
  }

  void incoming(String msg) {
    boolean before = wire.ready;
    wire.incoming(msg);
    if (!before && wire.ready) {
      step("VIDEO", "Aguardando o primeiro quadro…", "Waiting for first frame…");
      h.postDelayed(
          () -> {
            if (!closed && wire.ready)
              wire.text(
                  "control", obj("message", "gamepadChanged", "gamepadIndex", 0, "wasAdded", true));
          },
          500);
    }
  }

  void monitor() {
    if (closed || seen.get()) return;
    if (!web && pc != null) channelsOpen();
    if (channelsReady && !wire.ready && attempts < 3) {
      wire.open();
      attempts++;
    }
    if (wire.ready)
      wire.text("control", obj("message", "videoKeyframeRequested", "ifrRequested", true));
    if (web && pageReady) js("stats()");
    if (!web && pc != null && remote) {
      pc.getStats(
          report -> {
            for (RTCStats stat : report.getStatsMap().values()) {
              Map<String, Object> v = stat.getMembers();
              if ("inbound-rtp".equals(stat.getType()) && "video".equals(v.get("kind"))) {
                received = (long) num(v, "bytesReceived");
                decoded = (long) num(v, "framesDecoded");
              }
            }
          });
    }
    h.postDelayed(this::monitor, 2600);
  }

  String report() {
    return (web ? "WebView" : "Native")
        + " • "
        + phase
        + " • ICE "
        + locals.length()
        + "/"
        + added
        + " • "
        + (linked ? "online" : "offline")
        + " • ACK "
        + (wire.ready ? "✓" : "—")
        + " • RTP "
        + received / 1024
        + " KB • "
        + decoded
        + " frames";
  }

  void attach(MediaStreamTrack media) {
    if (closed || !(media instanceof VideoTrack) || !bound.add(media.id())) return;
    track = true;
    ((VideoTrack) media)
        .addSink(
            f -> {
              if (!closed && renderer != null) {
                renderer.onFrame(f);
                frame();
              }
            });
  }

  public void onTrack(RtpTransceiver tr) {
    attach(tr.getReceiver().track());
  }

  void iceConnected() {
    if (linked) return;
    linked = true;
    if (!channelsReady) step("SCTP", "Abrindo canais do Xbox…", "Opening Xbox channels…");
    if (!web) channelsOpen();
  }

  public void onConnectionChange(PeerConnection.PeerConnectionState state) {
    if (state == PeerConnection.PeerConnectionState.CONNECTED) post(this::iceConnected);
    if (state == PeerConnection.PeerConnectionState.FAILED) error("WebRTC • conexão encerrada");
  }

  int lastFrames;

  Stream(
      Activity a,
      Screen ui,
      Account account,
      String titleId,
      int height,
      int rate,
      int fps,
      boolean en,
      boolean web,
      int mode) {
    this.a = a;
    this.ui = ui;
    this.web = web;
    this.mode = mode;
    this.titleId = titleId;
    session = new Session(account, this, height, rate, fps, en);
    wire = new Wire(this, session.width, height);
  }

  void post(Runnable r) {
    h.post(
        () -> {
          if (!closed) r.run();
        });
  }

  void begin(FrameLayout box) {
    if (web) {
      browser = new WebView(a);
      WebSettings s = browser.getSettings();
      s.setJavaScriptEnabled(true);
      s.setMediaPlaybackRequiresUserGesture(false);
      s.setAllowFileAccess(false);
      s.setAllowContentAccess(false);
      s.setBlockNetworkLoads(true);
      browser.setFocusable(false);
      browser.addJavascriptInterface(new Bridge(), "Host");
      browser.setWebViewClient(
          new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
              return true;
            }
          });
      box.addView(browser, -1, -1);
      try {
        browser.loadDataWithBaseURL(
            "https://appassets.androidplatform.net/",
            new String(bytes(a.getAssets().open("rtc.html"), 90000), "UTF-8"),
            "text/html",
            "UTF-8",
            null);
      } catch (Exception e) {
        error(Net.error(e));
        return;
      }
    } else if (mode == 2) {
      direct = new SurfaceView(a);
      direct
          .getHolder()
          .addCallback(
              new SurfaceHolder.Callback() {
                public void surfaceCreated(SurfaceHolder sh) {
                  setupIfReady();
                }

                public void surfaceChanged(SurfaceHolder sh, int f, int w, int h) {}

                public void surfaceDestroyed(SurfaceHolder sh) {
                  if (!closed && pc != null) error("SurfaceView");
                }
              });
      box.addView(direct, -1, -1);
    } else {
      renderer = new SurfaceViewRenderer(a);
      box.addView(renderer, -1, -1);
    }
    session.start(titleId);
    h.post(sample);
    h.post(pad);
  }

  final Runnable pad =
      new Runnable() {
        public void run() {
          if (!closed) {
            wire.tick();
            h.postDelayed(this, 16);
          }
        }
      };
  final Runnable sample =
      new Runnable() {
        public void run() {
          if (closed) return;
          if (statsOn && seen.get()) {
            if (web) js("stats()");
            else if (pc != null)
              pc.getStats(
                  report -> {
                    double ping = -1;
                    Map<String, Object> v = null;
                    for (RTCStats s : report.getStatsMap().values()) {
                      Map<String, Object> m = s.getMembers();
                      if (s.getType().equals("inbound-rtp") && "video".equals(m.get("kind"))) v = m;
                      if (s.getType().equals("candidate-pair")
                          && m.containsKey("currentRoundTripTime"))
                        ping = num(m, "currentRoundTripTime") * 1000;
                    }
                    if (v == null) return;
                    long now = SystemClock.elapsedRealtime(),
                        count = (long) num(v, "bytesReceived");
                    int w = (int) num(v, "frameWidth"),
                        height = (int) num(v, "frameHeight"),
                        frames = (int) num(v, "framesDecoded");
                    if (mode == 2 && decoders != null) {
                      frames = decoders.frames;
                      w = decoders.width;
                      height = decoders.height;
                    }
                    String line =
                        String.format(
                            Locale.US,
                            "%d × %d  •  %s  •  RTT %s  •  %d ↓",
                            w,
                            height,
                            lastTime == 0
                                ? "…"
                                : String.format(
                                    Locale.US,
                                    "%.0f fps  •  %.1f Mbps",
                                    (frames - lastFrames) * 1000. / Math.max(1, now - lastTime),
                                    (count - lastBytes) * .008 / Math.max(1, now - lastTime)),
                            ping < 0 ? "—" : (int) ping + " ms",
                            (int) num(v, "packetsLost"));
                    lastTime = now;
                    lastFrames = frames;
                    lastBytes = count;
                    post(() -> ui.stats(line));
                  });
          }
          h.postDelayed(this, 1500);
        }
      };

  static double num(Map<String, Object> m, String k) {
    Object n = m.get(k);
    return n instanceof Number ? ((Number) n).doubleValue() : 0;
  }

  void js(String code) {
    if (browser != null && !closed) browser.evaluateJavascript(code, null);
  }

  void frame() {
    if (seen.compareAndSet(false, true)) post(ui::playing);
  }

  public void keyboard(String t, String initial, int max) {
    ui.keyboard(t, initial, max);
  }

  public void progress(String s, int p, int e) {
    post(() -> ui.progress(s, p, e));
  }

  public void error(String reason) {
    post(() -> ui.problem(reason));
  }

  public void offerReady() {
    post(
        () -> {
          configured = true;
          negotiating = true;
          step("SDP", "Negociando áudio e vídeo…", "Negotiating audio and video…");
          h.postDelayed(this::monitor, 2600);
          setupIfReady();
          h.postDelayed(
              () -> {
                if (!seen.get() && !closed)
                  error(
                      phase.equals("VIDEO") && received > 0
                          ? "WebRTC • decodificação sem imagem"
                          : "WebRTC • " + phase + " • tempo esgotado");
              },
              60000);
        });
  }

  void setupIfReady() {
    if (!configured || closed || pc != null) return;
    if (web) {
      if (pageReady) {
        configured = false;
        js("begin()");
      }
      return;
    }
    if (mode == 2 && !direct.getHolder().getSurface().isValid()) return;
    try {
      PeerConnectionFactory.initialize(
          PeerConnectionFactory.InitializationOptions.builder(a.getApplicationContext())
              .createInitializationOptions());
      egl = EglBase.create();
      if (renderer != null) {
        renderer.init(egl.getEglBaseContext(), null);
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT);
        renderer.setEnableHardwareScaler(true);
        renderer.setFpsReduction(session.fps);
      }
      decoders =
          new Decoders(
              egl.getEglBaseContext(),
              direct == null ? null : direct.getHolder().getSurface(),
              mode,
              this::frame,
              () -> error("MediaCodec • H.264"));
      if (decoders.getSupportedCodecs().length == 0) {
        error("H.264 • hardware");
        return;
      }
      factory =
          PeerConnectionFactory.builder()
              .setVideoDecoderFactory(decoders)
              .createPeerConnectionFactory();
      PeerConnection.RTCConfiguration cfg =
          new PeerConnection.RTCConfiguration(
              Arrays.asList(
                  PeerConnection.IceServer.builder("stun:stun.l.google.com:19302")
                      .createIceServer(),
                  PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478")
                      .createIceServer()));
      cfg.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
      cfg.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
      pc = factory.createPeerConnection(cfg, this);
      RtpTransceiver.RtpTransceiverInit init =
          new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY);
      pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, init);
      pc.addTransceiver(
          MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
          new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV));
      for (String name : new String[] {"chat", "control", "input", "message"}) {
        DataChannel.Init c = new DataChannel.Init();
        c.protocol = name.equals("input") ? "1.0" : name + "V1";
        DataChannel ch = pc.createDataChannel(name, c);
        channels.put(name, ch);
        ch.registerObserver(
            new DataChannel.Observer() {
              public void onBufferedAmountChange(long l) {}

              public void onStateChange() {
                post(Stream.this::channelsOpen);
              }

              public void onMessage(DataChannel.Buffer b) {
                if (name.equals("message")) {
                  String s = StandardCharsets.UTF_8.decode(b.data).toString();
                  post(() -> incoming(s));
                }
              }
            });
      }
      pc.createOffer(
          new Sdp() {
            public void onCreateSuccess(SessionDescription d) {
              post(
                  () ->
                      pc.setLocalDescription(
                          new Sdp() {
                            public void onSetSuccess() {
                              session.offer(d.description);
                            }
                          },
                          d));
            }
          },
          new MediaConstraints());
    } catch (Exception | LinkageError e) {
      error(Net.error(e));
    }
  }

  class Sdp implements SdpObserver {
    public void onCreateSuccess(SessionDescription d) {}

    public void onSetSuccess() {}

    public void onCreateFailure(String s) {
      error("WebRTC • offer");
    }

    public void onSetFailure(String s) {
      error("WebRTC • SDP");
    }
  }

  public void answer(String sdp) {
    post(
        () -> {
          step("ICE-L", "Buscando rotas de rede…", "Gathering network routes…");
          if (web) js("answer(" + JSONObject.quote(sdp) + ")");
          else
            pc.setRemoteDescription(
                new Sdp() {
                  public void onSetSuccess() {
                    post(
                        () -> {
                          remote = true;
                          if (!track) for (RtpReceiver r : pc.getReceivers()) attach(r.track());
                          gather();
                          h.postDelayed(
                              () -> {
                                complete = true;
                                gather();
                              },
                              7000);
                        });
                  }
                },
                new SessionDescription(SessionDescription.Type.ANSWER, sdp));
        });
  }

  void gather() {
    if (remote && complete && !iceSent && !closed) {
      iceSent = true;
      step("ICE-R", "Recebendo rotas do Xbox…", "Receiving Xbox routes…");
      try {
        session.ice(new JSONArray(locals.toString()));
      } catch (Exception e) {
        error("ICE • local");
      }
    }
  }

  public void candidates(JSONArray list) {
    post(
        () -> {
          if (!linked)
            step("ICE", "Conectando ao servidor de vídeo…", "Connecting to video server…");
          if (web) {
            js("ice(" + list + ")");
            return;
          }
          for (int i = 0; i < list.length(); i++) {
            JSONObject c = list.optJSONObject(i);
            if (c == null || !val(c, "candidate").startsWith("candidate:")) continue;
            if (pc.addIceCandidate(
                new IceCandidate(
                    c.optString("sdpMid", "0"), c.optInt("sdpMLineIndex", 0), val(c, "candidate"))))
              added++;
          }
          if (added == 0 && !linked) error("ICE • nenhuma rota remota aceita");
        });
  }

  public void send(String ch, String data, boolean binary) {
    if (closed) return;
    if (web) {
      js("tx(" + JSONObject.quote(ch) + "," + JSONObject.quote(data) + "," + binary + ")");
      return;
    }
    DataChannel d = channels.get(ch);
    if (d == null || d.state() != DataChannel.State.OPEN || d.bufferedAmount() > 262144) return;
    d.send(
        new DataChannel.Buffer(
            ByteBuffer.wrap(
                binary ? Base64.getDecoder().decode(data) : data.getBytes(StandardCharsets.UTF_8)),
            binary));
  }

  public void onIceCandidate(IceCandidate c) {
    post(
        () ->
            locals.put(
                obj("candidate", c.sdp, "sdpMid", c.sdpMid, "sdpMLineIndex", c.sdpMLineIndex)));
  }

  public void onIceGatheringChange(PeerConnection.IceGatheringState state) {
    if (state == PeerConnection.IceGatheringState.COMPLETE)
      post(
          () -> {
            complete = true;
            gather();
          });
  }

  public void onIceConnectionChange(PeerConnection.IceConnectionState state) {
    if (state == PeerConnection.IceConnectionState.CONNECTED
        || state == PeerConnection.IceConnectionState.COMPLETED) post(this::iceConnected);
    if (state == PeerConnection.IceConnectionState.FAILED) error("WebRTC • ICE");
  }

  public void onAddTrack(RtpReceiver r, MediaStream[] streams) {
    attach(r.track());
  }

  public void onSignalingChange(PeerConnection.SignalingState s) {}

  public void onIceConnectionReceivingChange(boolean b) {}

  public void onIceCandidatesRemoved(IceCandidate[] c) {}

  public void onAddStream(MediaStream s) {
    for (VideoTrack v : s.videoTracks) attach(v);
  }

  public void onRemoveStream(MediaStream s) {}

  public void onDataChannel(DataChannel c) {}

  public void onRenegotiationNeeded() {}

  class Bridge {
    @JavascriptInterface
    public void event(String name, String data) {
      post(
          () -> {
            switch (name) {
              case "ready":
                pageReady = true;
                setupIfReady();
                break;
              case "offer":
                session.offer(data);
                break;
              case "ice":
                try {
                  step("ICE-R", "Recebendo rotas do Xbox…", "Receiving Xbox routes…");
                  JSONArray list = new JSONArray(data);
                  for (int i = 0; i < list.length(); i++) locals.put(list.get(i));
                  session.ice(list);
                } catch (Exception e) {
                  error("ICE");
                }
                break;
              case "connected":
                iceConnected();
                break;
              case "accepted":
                added = Integer.parseInt(data);
                break;
              case "open":
                channelsOpen();
                break;
              case "msg":
                incoming(data);
                break;
              case "play":
                frame();
                break;
              case "rtp":
                String[] parts = data.split(",");
                if (parts.length == 2) {
                  received = Long.parseLong(parts[0]);
                  decoded = Long.parseLong(parts[1]);
                }
                break;
              case "stats":
                ui.stats(data);
                break;
              case "fail":
                error("WebView • " + data);
                break;
            }
          });
    }
  }

  void stop() {
    if (closed) return;
    closed = true;
    h.removeCallbacksAndMessages(null);
    session.stop();
    if (browser != null) {
      browser.removeJavascriptInterface("Host");
      ((ViewGroup) browser.getParent()).removeView(browser);
      browser.destroy();
      browser = null;
    }
    for (DataChannel c : channels.values()) {
      c.unregisterObserver();
      c.close();
      c.dispose();
    }
    channels.clear();
    if (pc != null) {
      pc.close();
      pc.dispose();
      pc = null;
    }
    if (factory != null) factory.dispose();
    if (renderer != null && egl != null) renderer.release();
    if (egl != null) egl.release();
  }
}
