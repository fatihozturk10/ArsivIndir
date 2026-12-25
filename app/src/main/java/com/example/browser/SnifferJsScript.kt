package com.example.browser

object SnifferJsScript {

    const val BRIDGE_NAME = "ArsivBridge"

    /**
     * Read-only multi-frame DOM, PerformanceObserver, and fetch/XHR sniffer script.
     * - Captures video streams, <video poster> / og:image thumbnails, duration, active player context
     *   (e.g. "Türkçe Dublaj", "Altyazılı", "Fragman", nearby headings), and <track> .vtt/.srt subtitles.
     * - Silently ignores blob: / mediasource: URLs so underlying .m3u8 / .mpd streams are captured.
     * - Detects EME DRM APIs without breaking playback.
     */
    val INJECTION_SCRIPT: String = """
        (function() {
          var BRIDGE = window.$BRIDGE_NAME;
          if (!BRIDGE) return;

          var globalSeen = window.__arsivGlobalSeen || Object.create(null);
          window.__arsivGlobalSeen = globalSeen;
          var globalSubSeen = window.__arsivSubSeen || Object.create(null);
          window.__arsivSubSeen = globalSubSeen;

          function resolveUrl(rawUrl, baseHref) {
            try {
              if (!rawUrl || typeof rawUrl !== 'string') return '';
              var trimmed = rawUrl.trim();
              if (!trimmed) return '';
              if (trimmed.indexOf('blob:') === 0 || trimmed.indexOf('mediasource:') === 0) return '';
              var resolved = new URL(trimmed, baseHref || window.location.href).href;
              if (resolved.indexOf('http://') !== 0 && resolved.indexOf('https://') !== 0) return '';
              return resolved;
            } catch (e) {
              return '';
            }
          }

          function findPagePoster(doc, baseHref) {
            try {
              var meta = doc.querySelector('meta[property="og:image"], meta[name="twitter:image"], meta[itemprop="thumbnailUrl"]');
              if (meta && meta.content) {
                var u = resolveUrl(meta.content, baseHref);
                if (u) return u;
              }
              var vid = doc.querySelector('video[poster]');
              if (vid && vid.poster) {
                var vp = resolveUrl(vid.poster, baseHref);
                if (vp) return vp;
              }
            } catch (e) {}
            return '';
          }

          function findActiveContextHint(doc, el) {
            try {
              var hints = [];
              var activeSel = doc.querySelectorAll('.active, [aria-selected="true"], .selected, .current');
              for (var i = 0; i < activeSel.length && i < 20; i++) {
                var txt = (activeSel[i].innerText || activeSel[i].textContent || '').trim();
                if (txt.length >= 3 && txt.length <= 42) {
                  var low = txt.toLowerCase();
                  if (low.indexOf('dublaj') !== -1 || low.indexOf('altyaz') !== -1 ||
                      low.indexOf('fragman') !== -1 || low.indexOf('orijinal') !== -1 ||
                      low.indexOf('part') !== -1 || low.indexOf('bölüm') !== -1 ||
                      low.indexOf('bolum') !== -1 || low.indexOf('sezon') !== -1 ||
                      low.indexOf('kaynak') !== -1 || low.indexOf('dual') !== -1) {
                    hints.push(txt.replace(/\s+/g, ' '));
                    break;
                  }
                }
              }
              if (el) {
                var aria = (el.getAttribute && (el.getAttribute('title') || el.getAttribute('aria-label'))) || '';
                if (aria.trim().length >= 3 && aria.trim().length <= 48) {
                  hints.push(aria.trim());
                }
              }
              if (hints.length > 0) return hints[0];
              var h1 = doc.querySelector('h1');
              if (h1 && h1.innerText) {
                var h1t = h1.innerText.trim().replace(/\s+/g, ' ');
                if (h1t.length >= 3 && h1t.length <= 64) return h1t;
              }
            } catch (e) {}
            return '';
          }

          function reportMedia(rawUrl, mime, width, height, baseHref, poster, durationSec, contextHint) {
            try {
              var resolved = resolveUrl(rawUrl, baseHref);
              if (!resolved) return;
              if (globalSeen[resolved]) return;
              globalSeen[resolved] = true;
              if (BRIDGE.onMediaFoundDetailed) {
                BRIDGE.onMediaFoundDetailed(
                  resolved,
                  mime || '',
                  width || 0,
                  height || 0,
                  poster || '',
                  durationSec || 0,
                  contextHint || ''
                );
              } else if (BRIDGE.onMediaFound) {
                BRIDGE.onMediaFound(resolved, mime || '', width || 0, height || 0);
              }
            } catch (err) {}
          }

          function reportSubtitle(rawUrl, lang, label, baseHref) {
            try {
              var resolved = resolveUrl(rawUrl, baseHref);
              if (!resolved) return;
              if (globalSubSeen[resolved]) return;
              globalSubSeen[resolved] = true;
              if (BRIDGE.onSubtitleFound) {
                BRIDGE.onSubtitleFound(resolved, lang || '', label || '');
              }
            } catch (err) {}
          }

          function reportDrm(reason) {
            try {
              if (BRIDGE.onDrmDetected) {
                BRIDGE.onDrmDetected(reason || 'DRM');
              }
            } catch (err) {}
          }

          function attachToWindow(win) {
            if (!win) return;
            try {
              var doc = win.document;
              if (!doc) return;
              var baseHref = win.location ? win.location.href : window.location.href;

              try {
                var pagePoster = findPagePoster(doc, baseHref);
                var pageCtx = findActiveContextHint(doc, null);
                if (BRIDGE.onPageContext && (pagePoster || pageCtx)) {
                  BRIDGE.onPageContext(pagePoster, pageCtx);
                }
              } catch (e) {}

              function inspectVideo(el) {
                if (!el) return;
                try {
                  var w = el.videoWidth || 0;
                  var h = el.videoHeight || 0;
                  var dur = (el.duration && isFinite(el.duration) && el.duration > 0) ? Math.round(el.duration) : 0;
                  var poster = resolveUrl(el.poster || '', baseHref) || findPagePoster(doc, baseHref);
                  var ctx = findActiveContextHint(doc, el);
                  if (el.mediaKeys) reportDrm('EME');
                  if (el.currentSrc) reportMedia(el.currentSrc, '', w, h, baseHref, poster, dur, ctx);
                  if (el.src) reportMedia(el.src, '', w, h, baseHref, poster, dur, ctx);
                  var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
                  for (var i = 0; i < sources.length; i++) {
                    var s = sources[i];
                    if (s && s.src) reportMedia(s.src, s.type || '', w, h, baseHref, poster, dur, ctx);
                  }
                  var tracks = el.querySelectorAll ? el.querySelectorAll('track') : [];
                  for (var t = 0; t < tracks.length; t++) {
                    var tr = tracks[t];
                    if (tr && tr.src) {
                      var kind = (tr.kind || '').toLowerCase();
                      if (!kind || kind === 'subtitles' || kind === 'captions') {
                        reportSubtitle(tr.src, tr.srclang || '', tr.label || '', baseHref);
                      }
                    }
                  }
                } catch (err) {}
              }

              function scanDoc() {
                try {
                  var videos = doc.querySelectorAll('video');
                  for (var i = 0; i < videos.length; i++) inspectVideo(videos[i]);
                  var sources = doc.querySelectorAll('source');
                  var fallbackPoster = findPagePoster(doc, baseHref);
                  var fallbackCtx = findActiveContextHint(doc, null);
                  for (var j = 0; j < sources.length; j++) {
                    var s = sources[j];
                    if (s && s.src) reportMedia(s.src, s.type || '', 0, 0, baseHref, fallbackPoster, 0, fallbackCtx);
                  }
                  var allTracks = doc.querySelectorAll('track[src]');
                  for (var t = 0; t < allTracks.length; t++) {
                    var tr = allTracks[t];
                    if (tr && tr.src) {
                      reportSubtitle(tr.src, tr.srclang || '', tr.label || '', baseHref);
                    }
                  }
                  var iframes = doc.querySelectorAll('iframe');
                  for (var k = 0; k < iframes.length; k++) {
                    try {
                      if (iframes[k].contentWindow) {
                        attachToWindow(iframes[k].contentWindow);
                      }
                    } catch (crossOriginErr) {}
                  }
                } catch (err) {}
              }

              if (win.__arsivFrameHooked) {
                scanDoc();
                return;
              }
              win.__arsivFrameHooked = true;

              if (typeof win.fetch === 'function') {
                var origFetch = win.fetch;
                win.fetch = function(input, init) {
                  try {
                    var reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                    if (reqUrl) {
                      var low = reqUrl.toLowerCase();
                      if (low.indexOf('.vtt') !== -1 || low.indexOf('.srt') !== -1) {
                        reportSubtitle(reqUrl, '', '', baseHref);
                      } else {
                        reportMedia(reqUrl, '', 0, 0, baseHref, '', 0, '');
                      }
                    }
                  } catch (e) {}
                  var promise = origFetch.apply(this, arguments);
                  try {
                    if (promise && typeof promise.then === 'function') {
                      promise.then(function(resp) {
                        try {
                          if (resp && resp.url) {
                            var ct = resp.headers ? (resp.headers.get('content-type') || '') : '';
                            var rLow = resp.url.toLowerCase();
                            if (ct.indexOf('vtt') !== -1 || ct.indexOf('subrip') !== -1 || rLow.indexOf('.vtt') !== -1 || rLow.indexOf('.srt') !== -1) {
                              reportSubtitle(resp.url, '', '', baseHref);
                            } else {
                              reportMedia(resp.url, ct, 0, 0, baseHref, '', 0, '');
                            }
                          }
                        } catch (e) {}
                      }).catch(function() {});
                    }
                  } catch (e) {}
                  return promise;
                };
              }

              if (win.XMLHttpRequest && win.XMLHttpRequest.prototype) {
                var origOpen = win.XMLHttpRequest.prototype.open;
                var origSend = win.XMLHttpRequest.prototype.send;
                win.XMLHttpRequest.prototype.open = function(method, url) {
                  try {
                    this.__arsivUrl = url;
                    if (url) {
                      var low = ('' + url).toLowerCase();
                      if (low.indexOf('.vtt') !== -1 || low.indexOf('.srt') !== -1) {
                        reportSubtitle(url, '', '', baseHref);
                      } else {
                        reportMedia(url, '', 0, 0, baseHref, '', 0, '');
                      }
                    }
                  } catch (e) {}
                  return origOpen.apply(this, arguments);
                };
                win.XMLHttpRequest.prototype.send = function() {
                  try {
                    this.addEventListener('load', function() {
                      try {
                        var finalUrl = this.responseURL || this.__arsivUrl || '';
                        var ct = this.getResponseHeader ? (this.getResponseHeader('content-type') || '') : '';
                        if (finalUrl) {
                          var fLow = finalUrl.toLowerCase();
                          if (ct.indexOf('vtt') !== -1 || ct.indexOf('subrip') !== -1 || fLow.indexOf('.vtt') !== -1 || fLow.indexOf('.srt') !== -1) {
                            reportSubtitle(finalUrl, '', '', baseHref);
                          } else {
                            reportMedia(finalUrl, ct, 0, 0, baseHref, '', 0, '');
                          }
                        }
                      } catch (e) {}
                    });
                  } catch (e) {}
                  return origSend.apply(this, arguments);
                };
              }

              if (typeof win.PerformanceObserver === 'function') {
                try {
                  var po = new win.PerformanceObserver(function(list) {
                    var entries = list.getEntries();
                    for (var i = 0; i < entries.length; i++) {
                      var entry = entries[i];
                      if (entry && entry.name) {
                        var eLow = entry.name.toLowerCase();
                        if (eLow.indexOf('.vtt') !== -1 || eLow.indexOf('.srt') !== -1) {
                          reportSubtitle(entry.name, '', '', baseHref);
                        } else if (entry.initiatorType === 'fetch' || entry.initiatorType === 'xmlhttprequest' || entry.initiatorType === 'video' || entry.initiatorType === 'media' || entry.initiatorType === 'other') {
                          reportMedia(entry.name, '', 0, 0, baseHref, '', 0, '');
                        }
                      }
                    }
                  });
                  po.observe({ entryTypes: ['resource'] });
                } catch (e) {}
              }

              if (win.navigator && typeof win.navigator.requestMediaKeySystemAccess === 'function') {
                var origEme = win.navigator.requestMediaKeySystemAccess.bind(win.navigator);
                win.navigator.requestMediaKeySystemAccess = function(keySystem, configs) {
                  reportDrm(keySystem || 'EME');
                  return origEme(keySystem, configs);
                };
              }
              if (win.HTMLMediaElement && win.HTMLMediaElement.prototype && win.HTMLMediaElement.prototype.setMediaKeys) {
                var origSetKeys = win.HTMLMediaElement.prototype.setMediaKeys;
                win.HTMLMediaElement.prototype.setMediaKeys = function(keys) {
                  if (keys) reportDrm('EME');
                  return origSetKeys.apply(this, arguments);
                };
              }

              try {
                var observer = new win.MutationObserver(function(mutations) {
                  for (var i = 0; i < mutations.length; i++) {
                    var m = mutations[i];
                    if (m.type === 'attributes' && m.target) {
                      var tag = m.target.tagName ? m.target.tagName.toUpperCase() : '';
                      if (tag === 'VIDEO') inspectVideo(m.target);
                      else if (tag === 'SOURCE' && m.target.src) reportMedia(m.target.src, m.target.type || '', 0, 0, baseHref, '', 0, '');
                      else if (tag === 'TRACK' && m.target.src) reportSubtitle(m.target.src, m.target.srclang || '', m.target.label || '', baseHref);
                    } else if (m.addedNodes) {
                      for (var j = 0; j < m.addedNodes.length; j++) {
                        var node = m.addedNodes[j];
                        if (!node || node.nodeType !== 1) continue;
                        var nTag = node.tagName ? node.tagName.toUpperCase() : '';
                        if (nTag === 'VIDEO') inspectVideo(node);
                        else if (nTag === 'SOURCE' && node.src) reportMedia(node.src, node.type || '', 0, 0, baseHref, '', 0, '');
                        else if (nTag === 'TRACK' && node.src) reportSubtitle(node.src, node.srclang || '', node.label || '', baseHref);
                        else if (nTag === 'IFRAME') {
                          node.addEventListener('load', function() {
                            try { if (this.contentWindow) attachToWindow(this.contentWindow); } catch (e) {}
                          });
                          try { if (node.contentWindow) attachToWindow(node.contentWindow); } catch (e) {}
                        } else if (node.querySelectorAll) {
                          var nested = node.querySelectorAll('video, source, track, iframe');
                          for (var k = 0; k < nested.length; k++) {
                            var el = nested[k];
                            var eTag = el.tagName ? el.tagName.toUpperCase() : '';
                            if (eTag === 'VIDEO') inspectVideo(el);
                            else if (eTag === 'SOURCE' && el.src) reportMedia(el.src, el.type || '', 0, 0, baseHref, '', 0, '');
                            else if (eTag === 'TRACK' && el.src) reportSubtitle(el.src, el.srclang || '', el.label || '', baseHref);
                            else if (eTag === 'IFRAME') {
                              try { if (el.contentWindow) attachToWindow(el.contentWindow); } catch (e) {}
                            }
                          }
                        }
                      }
                    }
                  }
                });
                var root = doc.documentElement || doc.body;
                if (root) {
                  observer.observe(root, {
                    childList: true,
                    subtree: true,
                    attributes: true,
                    attributeFilter: ['src', 'currentSrc', 'poster']
                  });
                }
              } catch (e) {}

              doc.addEventListener('play', function(ev) {
                if (ev && ev.target && ev.target.tagName && ev.target.tagName.toUpperCase() === 'VIDEO') {
                  inspectVideo(ev.target);
                }
              }, true);
              doc.addEventListener('loadedmetadata', function(ev) {
                if (ev && ev.target && ev.target.tagName && ev.target.tagName.toUpperCase() === 'VIDEO') {
                  inspectVideo(ev.target);
                }
              }, true);

              scanDoc();
            } catch (frameErr) {}
          }

          attachToWindow(window);
        })();
    """.trimIndent()
}
