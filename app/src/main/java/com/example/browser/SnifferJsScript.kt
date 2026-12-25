package com.example.browser

object SnifferJsScript {

    const val BRIDGE_NAME = "ArsivBridge"

    /**
     * Read-only multi-frame DOM, PerformanceObserver, and fetch/XHR sniffer script.
     * - Recursively attaches to main window and all accessible same-origin <iframe> windows
     *   (cross-origin iframes are captured natively by WebViewClient.shouldInterceptRequest).
     * - Silently ignores blob: / mediasource: URLs so underlying .m3u8 / .mpd streams are captured.
     * - Continues listening after user taps Play via MutationObserver, play/loadedmetadata listeners,
     *   PerformanceObserver resource timing, and fetch/XHR hooks.
     * - Detects EME DRM APIs (requestMediaKeySystemAccess / setMediaKeys) without breaking playback.
     */
    val INJECTION_SCRIPT: String = """
        (function() {
          var BRIDGE = window.$BRIDGE_NAME;
          if (!BRIDGE) return;

          var globalSeen = window.__arsivGlobalSeen || Object.create(null);
          window.__arsivGlobalSeen = globalSeen;

          function reportMedia(rawUrl, mime, width, height, baseHref) {
            try {
              if (!rawUrl || typeof rawUrl !== 'string') return;
              var trimmed = rawUrl.trim();
              if (!trimmed) return;
              // Silently filter blob:/mediasource: so underlying network .m3u8/.mpd is captured instead
              if (trimmed.indexOf('blob:') === 0 || trimmed.indexOf('mediasource:') === 0) {
                return;
              }
              var resolved = trimmed;
              try {
                resolved = new URL(trimmed, baseHref || window.location.href).href;
              } catch (e) {}
              if (resolved.indexOf('http://') !== 0 && resolved.indexOf('https://') !== 0) return;
              if (globalSeen[resolved]) return;
              globalSeen[resolved] = true;
              if (BRIDGE.onMediaFound) {
                BRIDGE.onMediaFound(resolved, mime || '', width || 0, height || 0);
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

              function inspectVideo(el) {
                if (!el) return;
                try {
                  var w = el.videoWidth || 0;
                  var h = el.videoHeight || 0;
                  if (el.mediaKeys) reportDrm('EME');
                  if (el.currentSrc) reportMedia(el.currentSrc, '', w, h, baseHref);
                  if (el.src) reportMedia(el.src, '', w, h, baseHref);
                  var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
                  for (var i = 0; i < sources.length; i++) {
                    var s = sources[i];
                    if (s && s.src) reportMedia(s.src, s.type || '', w, h, baseHref);
                  }
                } catch (err) {}
              }

              function scanDoc() {
                try {
                  var videos = doc.querySelectorAll('video');
                  for (var i = 0; i < videos.length; i++) inspectVideo(videos[i]);
                  var sources = doc.querySelectorAll('source');
                  for (var j = 0; j < sources.length; j++) {
                    var s = sources[j];
                    if (s && s.src) reportMedia(s.src, s.type || '', 0, 0, baseHref);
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

              // Non-destructive fetch hook
              if (typeof win.fetch === 'function') {
                var origFetch = win.fetch;
                win.fetch = function(input, init) {
                  try {
                    var reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                    if (reqUrl) reportMedia(reqUrl, '', 0, 0, baseHref);
                  } catch (e) {}
                  var promise = origFetch.apply(this, arguments);
                  try {
                    if (promise && typeof promise.then === 'function') {
                      promise.then(function(resp) {
                        try {
                          if (resp && resp.url) {
                            var ct = resp.headers ? (resp.headers.get('content-type') || '') : '';
                            reportMedia(resp.url, ct, 0, 0, baseHref);
                          }
                        } catch (e) {}
                      }).catch(function() {});
                    }
                  } catch (e) {}
                  return promise;
                };
              }

              // Non-destructive XMLHttpRequest hook
              if (win.XMLHttpRequest && win.XMLHttpRequest.prototype) {
                var origOpen = win.XMLHttpRequest.prototype.open;
                var origSend = win.XMLHttpRequest.prototype.send;
                win.XMLHttpRequest.prototype.open = function(method, url) {
                  try {
                    this.__arsivUrl = url;
                    if (url) reportMedia(url, '', 0, 0, baseHref);
                  } catch (e) {}
                  return origOpen.apply(this, arguments);
                };
                win.XMLHttpRequest.prototype.send = function() {
                  try {
                    this.addEventListener('load', function() {
                      try {
                        var finalUrl = this.responseURL || this.__arsivUrl || '';
                        var ct = this.getResponseHeader ? (this.getResponseHeader('content-type') || '') : '';
                        if (finalUrl) reportMedia(finalUrl, ct, 0, 0, baseHref);
                      } catch (e) {}
                    });
                  } catch (e) {}
                  return origSend.apply(this, arguments);
                };
              }

              // Observe post-Play resource loads even if fetch/XHR was cached earlier
              if (typeof win.PerformanceObserver === 'function') {
                try {
                  var po = new win.PerformanceObserver(function(list) {
                    var entries = list.getEntries();
                    for (var i = 0; i < entries.length; i++) {
                      var entry = entries[i];
                      if (entry && entry.name && (entry.initiatorType === 'fetch' || entry.initiatorType === 'xmlhttprequest' || entry.initiatorType === 'video' || entry.initiatorType === 'media' || entry.initiatorType === 'other')) {
                        reportMedia(entry.name, '', 0, 0, baseHref);
                      }
                    }
                  });
                  po.observe({ entryTypes: ['resource'] });
                } catch (e) {}
              }

              // Detect EME DRM requests without blocking playback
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

              // Continuous MutationObserver for dynamic <video>, <source>, and <iframe> injections
              try {
                var observer = new win.MutationObserver(function(mutations) {
                  for (var i = 0; i < mutations.length; i++) {
                    var m = mutations[i];
                    if (m.type === 'attributes' && m.target) {
                      var tag = m.target.tagName ? m.target.tagName.toUpperCase() : '';
                      if (tag === 'VIDEO') inspectVideo(m.target);
                      else if (tag === 'SOURCE' && m.target.src) reportMedia(m.target.src, m.target.type || '', 0, 0, baseHref);
                    } else if (m.addedNodes) {
                      for (var j = 0; j < m.addedNodes.length; j++) {
                        var node = m.addedNodes[j];
                        if (!node || node.nodeType !== 1) continue;
                        var nTag = node.tagName ? node.tagName.toUpperCase() : '';
                        if (nTag === 'VIDEO') inspectVideo(node);
                        else if (nTag === 'SOURCE' && node.src) reportMedia(node.src, node.type || '', 0, 0, baseHref);
                        else if (nTag === 'IFRAME') {
                          node.addEventListener('load', function() {
                            try { if (this.contentWindow) attachToWindow(this.contentWindow); } catch (e) {}
                          });
                          try { if (node.contentWindow) attachToWindow(node.contentWindow); } catch (e) {}
                        } else if (node.querySelectorAll) {
                          var nested = node.querySelectorAll('video, source, iframe');
                          for (var k = 0; k < nested.length; k++) {
                            var el = nested[k];
                            var eTag = el.tagName ? el.tagName.toUpperCase() : '';
                            if (eTag === 'VIDEO') inspectVideo(el);
                            else if (eTag === 'SOURCE' && el.src) reportMedia(el.src, el.type || '', 0, 0, baseHref);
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
                    attributeFilter: ['src', 'currentSrc']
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
