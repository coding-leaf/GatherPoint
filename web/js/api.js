(function (global) {
  'use strict';

  var memoryStore = new Map();
  var toastTimer = null;

  function readStorage(key) {
    try {
      return global.localStorage.getItem(key);
    } catch (_err) {
      return memoryStore.has(key) ? memoryStore.get(key) : null;
    }
  }

  function writeStorage(key, value) {
    try {
      global.localStorage.setItem(key, value);
    } catch (_err) {
      memoryStore.set(key, value);
    }
  }

  function generateUuidV4() {
    if (global.crypto && typeof global.crypto.randomUUID === 'function') {
      return global.crypto.randomUUID();
    }
    var bytes = new Uint8Array(16);
    if (global.crypto && typeof global.crypto.getRandomValues === 'function') {
      global.crypto.getRandomValues(bytes);
    } else {
      for (var i = 0; i < 16; i += 1) {
        bytes[i] = Math.floor(Math.random() * 256);
      }
    }
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    var hex = Array.from(bytes, function (b) {
      return b.toString(16).padStart(2, '0');
    }).join('');
    return (
      hex.slice(0, 8) + '-' +
      hex.slice(8, 12) + '-' +
      hex.slice(12, 16) + '-' +
      hex.slice(16, 20) + '-' +
      hex.slice(20)
    );
  }

  function getShareCodeFromPath() {
    var path = (global.location && global.location.pathname) || '';
    var match = path.match(/\/(?:s|join)\/([A-Za-z0-9]+)\/?$/);
    if (match && match[1]) {
      return match[1].toUpperCase();
    }
    try {
      var params = new URLSearchParams(global.location.search || '');
      var code = params.get('code');
      if (code) {
        return code.trim().toUpperCase();
      }
    } catch (_err) {
      // Ignore URLSearchParams issues
    }
    return '';
  }

  function isWeChatBrowser() {
    var ua = (global.navigator && global.navigator.userAgent) || '';
    return /MicroMessenger/i.test(ua);
  }

  function copyText(text) {
    if (global.navigator && global.navigator.clipboard && typeof global.navigator.clipboard.writeText === 'function') {
      return global.navigator.clipboard.writeText(text).then(
        function () {
          return true;
        },
        function () {
          return fallbackCopyText(text);
        }
      );
    }
    return Promise.resolve(fallbackCopyText(text));
  }

  function fallbackCopyText(text) {
    try {
      var ta = global.document.createElement('textarea');
      ta.value = text;
      ta.setAttribute('readonly', 'readonly');
      ta.style.position = 'fixed';
      ta.style.top = '-9999px';
      ta.style.opacity = '0';
      global.document.body.appendChild(ta);
      ta.focus();
      ta.select();
      var ok = global.document.execCommand('copy');
      global.document.body.removeChild(ta);
      return Boolean(ok);
    } catch (_err) {
      return false;
    }
  }

  function showToast(message) {
    var el = global.document.getElementById('toast');
    if (!el || !message) {
      return;
    }
    el.textContent = message;
    el.classList.add('is-visible');
    if (toastTimer) {
      global.clearTimeout(toastTimer);
    }
    toastTimer = global.setTimeout(function () {
      el.classList.remove('is-visible');
    }, 2400);
  }

  function getOrCreateClientKey(shareCode) {
    var code = String(shareCode || 'default').toUpperCase();
    var storageKey = 'gp_client_key_' + code;
    var existing = readStorage(storageKey);
    if (existing && existing.length >= 8 && existing.length <= 128) {
      return existing;
    }
    var created = generateUuidV4();
    writeStorage(storageKey, created);
    return created;
  }

  function getSavedSubmission(shareCode) {
    var code = String(shareCode || '').toUpperCase();
    if (!code) {
      return null;
    }
    var raw = readStorage('gp_submission_' + code);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw);
    } catch (_err) {
      return null;
    }
  }

  function saveSubmission(shareCode, data) {
    var code = String(shareCode || '').toUpperCase();
    if (!code || !data) {
      return;
    }
    writeStorage('gp_submission_' + code, JSON.stringify(data));
  }

  function getSavedCheckin(shareCode) {
    var code = String(shareCode || '').toUpperCase();
    if (!code) {
      return null;
    }
    var raw = readStorage('gp_checkin_' + code);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw);
    } catch (_err) {
      return null;
    }
  }

  function saveCheckin(shareCode, data) {
    var code = String(shareCode || '').toUpperCase();
    if (!code || !data) {
      return;
    }
    writeStorage('gp_checkin_' + code, JSON.stringify(data));
  }

  function friendlyErrorMessage(status, payload) {
    var serverMsg = payload && payload.error && typeof payload.error.message === 'string'
      ? payload.error.message.trim()
      : '';
    var code = payload && payload.error && typeof payload.error.code === 'string'
      ? payload.error.code
      : '';

    if (status === 404 || code === 'SESSION_NOT_FOUND') {
      return '没找到这场聚会，请确认链接是否正确';
    }
    if (status === 410 || code === 'SESSION_EXPIRED') {
      return '这个分享链接已超过 7 天有效期';
    }
    if (code === 'PARTICIPANT_LIMIT_REACHED') {
      return serverMsg || '本局已满 8 人，请联系团长调整';
    }
    if (code === 'SESSION_LOCKED') {
      return serverMsg || '聚会状态已变化，请刷新页面看看最新安排';
    }
    if (status === 429 || code === 'RATE_LIMITED') {
      return '操作有点频繁，请稍等几秒再试';
    }
    if (status === 422 || code === 'VALIDATION_ERROR') {
      return '填写内容好像不太完整，请检查后再提交';
    }
    if (serverMsg && /[\u4e00-\u9fa5]/.test(serverMsg) && !/[A-Za-z0-9_-]{8,}/.test(serverMsg)) {
      return serverMsg;
    }
    if (status >= 500) {
      return '服务器暂时开小差了，请稍后再试';
    }
    return '请求失败，请检查网络后再试';
  }

  function requestJson(url, options) {
    return global.fetch(url, options).then(
      function (response) {
        return response.text().then(function (text) {
          var payload = null;
          if (text) {
            try {
              payload = JSON.parse(text);
            } catch (_err) {
              payload = null;
            }
          }
          if (!response.ok) {
            var err = new Error(friendlyErrorMessage(response.status, payload));
            err.status = response.status;
            err.code = payload && payload.error ? payload.error.code : '';
            throw err;
          }
          return payload;
        });
      },
      function () {
        var netErr = new Error('网络好像断了，请检查后重试');
        netErr.status = 0;
        netErr.code = 'NETWORK_ERROR';
        throw netErr;
      }
    );
  }

  function fetchPublicSession(shareCode) {
    var code = encodeURIComponent(String(shareCode || '').toUpperCase());
    return requestJson('/api/v1/public/sessions/' + code, {
      method: 'GET',
      cache: 'no-store',
      headers: {
        Accept: 'application/json'
      }
    });
  }

  function searchLandmarks(shareCode, city, keyword) {
    var code = String(shareCode || '').toUpperCase();
    return requestJson('/api/v1/geo/search', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        'X-Share-Code': code
      },
      body: JSON.stringify({
        city: String(city || '').trim(),
        keyword: String(keyword || '').trim()
      })
    });
  }

  function submitParticipant(shareCode, payload) {
    var code = String(shareCode || '').toUpperCase();
    var reqHeaders = {
      'Content-Type': 'application/json',
      Accept: 'application/json'
    };
    reqHeaders['Idempotency-Key'] = getOrCreateClientKey(code);
    return requestJson('/api/v1/public/sessions/' + encodeURIComponent(code) + '/participants', {
      method: 'POST',
      headers: reqHeaders,
      body: JSON.stringify(payload)
    });
  }

  function upsertCheckin(shareCode, payload) {
    var code = String(shareCode || '').toUpperCase();
    var reqHeaders = {
      'Content-Type': 'application/json',
      Accept: 'application/json'
    };
    reqHeaders['Idempotency-Key'] = getOrCreateClientKey(code);
    return requestJson('/api/v1/public/sessions/' + encodeURIComponent(code) + '/checkin', {
      method: 'PUT',
      headers: reqHeaders,
      body: JSON.stringify(payload)
    });
  }

  global.GPApi = {
    getShareCodeFromPath: getShareCodeFromPath,
    isWeChatBrowser: isWeChatBrowser,
    copyText: copyText,
    showToast: showToast,
    getOrCreateClientKey: getOrCreateClientKey,
    getSavedSubmission: getSavedSubmission,
    saveSubmission: saveSubmission,
    getSavedCheckin: getSavedCheckin,
    saveCheckin: saveCheckin,
    fetchPublicSession: fetchPublicSession,
    searchLandmarks: searchLandmarks,
    submitParticipant: submitParticipant,
    upsertCheckin: upsertCheckin
  };
}(window));
