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

  function recentOriginsStorageKey(city) {
    var cleanCity = String(city || 'default').trim().replace(/市$/, '') || 'default';
    return 'gp_recent_origins_' + cleanCity;
  }

  function normalizeOrigin(item) {
    if (!item || typeof item !== 'object') {
      return null;
    }
    var name = typeof item.name === 'string' ? item.name.trim() : '';
    var lat = Number(item.gcj02_lat);
    var lng = Number(item.gcj02_lng);
    if (!name || !Number.isFinite(lat) || !Number.isFinite(lng)) {
      return null;
    }
    return {
      name: name,
      address: typeof item.address === 'string' ? item.address.trim() : '',
      district: typeof item.district === 'string' ? item.district.trim() : '',
      gcj02_lat: lat,
      gcj02_lng: lng
    };
  }

  function getRecentOrigins(city) {
    var raw = readStorage(recentOriginsStorageKey(city));
    if (!raw) {
      return [];
    }
    try {
      var parsed = JSON.parse(raw);
      if (!Array.isArray(parsed)) {
        return [];
      }
      var result = [];
      for (var i = 0; i < parsed.length && result.length < 3; i += 1) {
        var norm = normalizeOrigin(parsed[i]);
        if (norm) {
          result.push(norm);
        }
      }
      return result;
    } catch (_err) {
      return [];
    }
  }

  function saveRecentOrigin(city, origin) {
    var norm = normalizeOrigin(origin);
    if (!norm) {
      return [];
    }
    var existing = getRecentOrigins(city);
    var next = [norm];
    for (var i = 0; i < existing.length && next.length < 3; i += 1) {
      var item = existing[i];
      var isSame = item.name === norm.name ||
        (Math.abs(item.gcj02_lat - norm.gcj02_lat) < 1e-5 && Math.abs(item.gcj02_lng - norm.gcj02_lng) < 1e-5);
      if (!isSame) {
        next.push(item);
      }
    }
    writeStorage(recentOriginsStorageKey(city), JSON.stringify(next));
    return next;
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
      return serverMsg || '本局人数已满，请联系团长调整';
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

  function reverseGeocode(shareCode, lat, lng, city) {
    var code = String(shareCode || '').toUpperCase();
    return requestJson('/api/v1/geo/regeo', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        'X-Share-Code': code
      },
      body: JSON.stringify({
        lat: Number(lat),
        lng: Number(lng),
        city: city ? String(city).trim() : null
      })
    });
  }

  function transformLat(x, y) {
    var pi = Math.PI;
    var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * Math.sqrt(Math.abs(x));
    ret += ((20.0 * Math.sin(6.0 * x * pi) + 20.0 * Math.sin(2.0 * x * pi)) * 2.0) / 3.0;
    ret += ((20.0 * Math.sin(y * pi) + 40.0 * Math.sin((y / 3.0) * pi)) * 2.0) / 3.0;
    ret += ((160.0 * Math.sin((y / 12.0) * pi) + 320.0 * Math.sin((y * pi) / 30.0)) * 2.0) / 3.0;
    return ret;
  }

  function transformLng(x, y) {
    var pi = Math.PI;
    var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * Math.sqrt(Math.abs(x));
    ret += ((20.0 * Math.sin(6.0 * x * pi) + 20.0 * Math.sin(2.0 * x * pi)) * 2.0) / 3.0;
    ret += ((20.0 * Math.sin(x * pi) + 40.0 * Math.sin((x / 3.0) * pi)) * 2.0) / 3.0;
    ret += ((150.0 * Math.sin((x / 12.0) * pi) + 300.0 * Math.sin((x / 30.0) * pi)) * 2.0) / 3.0;
    return ret;
  }

  function wgs84ToChinaCoords(lat, lng) {
    var latNum = Number(lat);
    var lngNum = Number(lng);
    if (
      !Number.isFinite(latNum) ||
      !Number.isFinite(lngNum) ||
      lngNum < 72.004 ||
      lngNum > 137.8347 ||
      latNum < 0.8293 ||
      latNum > 55.8271
    ) {
      return { lat: latNum, lng: lngNum, outOfChina: true };
    }
    var pi = Math.PI;
    var a = 6378245.0;
    var ee = 0.00669342162296594323;
    var dLat = transformLat(lngNum - 105.0, latNum - 35.0);
    var dLng = transformLng(lngNum - 105.0, latNum - 35.0);
    var radLat = (latNum / 180.0) * pi;
    var magic = Math.sin(radLat);
    magic = 1.0 - ee * magic * magic;
    var sqrtMagic = Math.sqrt(magic);
    dLat = (dLat * 180.0) / (((a * (1.0 - ee)) / (magic * sqrtMagic)) * pi);
    dLng = (dLng * 180.0) / ((a / sqrtMagic) * Math.cos(radLat) * pi);
    return {
      lat: Number((latNum + dLat).toFixed(6)),
      lng: Number((lngNum + dLng).toFixed(6)),
      outOfChina: false
    };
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
    getRecentOrigins: getRecentOrigins,
    saveRecentOrigin: saveRecentOrigin,
    fetchPublicSession: fetchPublicSession,
    searchLandmarks: searchLandmarks,
    reverseGeocode: reverseGeocode,
    wgs84ToChinaCoords: wgs84ToChinaCoords,
    submitParticipant: submitParticipant,
    upsertCheckin: upsertCheckin
  };
}(window));
