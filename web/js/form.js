(function (global) {
  'use strict';

  var MODE_LABELS = {
    DINING_ONLY: '只吃正餐',
    COMBO: '正餐 + 室内续摊'
  };

  var TIME_SLOT_LABELS = {
    LUNCH: '午餐',
    AFTERNOON_TEA: '下午茶',
    DINNER: '晚餐',
    LATE_NIGHT: '夜宵'
  };

  var TRAVEL_MODES = [
    { value: 'TRANSIT', label: '地铁公交' },
    { value: 'TAXI', label: '打车' },
    { value: 'DRIVING', label: '自驾' }
  ];

  var BUDGET_OPTIONS = [
    { value: 80, label: '¥80以内' },
    { value: 120, label: '¥120以内' },
    { value: 200, label: '¥200以内' },
    { value: 350, label: '¥350+' }
  ];

  var HARD_AVOID_OPTIONS = [
    { value: 'NO_SPICY', label: '不吃辣' },
    { value: 'NO_SEAFOOD', label: '不吃海鲜' },
    { value: 'HALAL', label: '清真' },
    { value: 'NO_BEEF_LAMB', label: '不吃牛羊' },
    { value: 'VEGETARIAN', label: '素食' },
    { value: 'NO_ALCOHOL', label: '不喝酒' }
  ];

  var TOP_CATEGORIES = [
    { value: 'HOTPOT', label: '火锅' },
    { value: 'BBQ', label: '烧烤烤肉' },
    { value: 'SICHUAN_HUNAN', label: '川湘菜' },
    { value: 'CANTON_ZHEJIANG', label: '粤浙菜' },
    { value: 'JAPANESE_KOREAN', label: '日韩料理' },
    { value: 'WESTERN', label: '西餐' }
  ];

  var MORE_CATEGORIES = [
    { value: 'REGIONAL_CN', label: '地方菜' },
    { value: 'BUFFET', label: '自助餐' },
    { value: 'COFFEE_TEA_DESSERT', label: '咖啡甜品' },
    { value: 'LOUNGE_BAR', label: '小酒馆' },
    { value: 'KTV', label: 'KTV' },
    { value: 'BOARD_GAME', label: '桌游' },
    { value: 'BILLIARDS', label: '台球' },
    { value: 'ARCADE_CAFE', label: '电玩咖' },
    { value: 'CINEMA', label: '电影' },
    { value: 'MUSEUM_PARK', label: '展览公园' }
  ];

  var ALL_LABELS = {};
  HARD_AVOID_OPTIONS.forEach(function (item) {
    ALL_LABELS[item.value] = item.label;
  });
  TOP_CATEGORIES.concat(MORE_CATEGORIES).forEach(function (item) {
    ALL_LABELS[item.value] = item.label;
  });
  TRAVEL_MODES.forEach(function (item) {
    ALL_LABELS[item.value] = item.label;
  });
  ALL_LABELS.WALKING = '步行';

  function el(tag, attrs, children) {
    var node = global.document.createElement(tag);
    if (attrs) {
      Object.keys(attrs).forEach(function (key) {
        var val = attrs[key];
        if (val === null || val === undefined || val === false) {
          return;
        }
        if (key === 'className') {
          node.className = val;
        } else if (key === 'text') {
          node.textContent = String(val);
        } else if (key.slice(0, 2) === 'on' && typeof val === 'function') {
          node.addEventListener(key.slice(2).toLowerCase(), val);
        } else if (val === true) {
          node.setAttribute(key, '');
        } else {
          node.setAttribute(key, String(val));
        }
      });
    }
    if (Array.isArray(children)) {
      children.forEach(function (child) {
        if (child === null || child === undefined || child === false) {
          return;
        }
        if (typeof child === 'string' || typeof child === 'number') {
          node.appendChild(global.document.createTextNode(String(child)));
        } else {
          node.appendChild(child);
        }
      });
    }
    return node;
  }

  function svgEl(tag, attrs, children) {
    var node = global.document.createElementNS('http://www.w3.org/2000/svg', tag);
    if (attrs) {
      Object.keys(attrs).forEach(function (k) {
        node.setAttribute(k, String(attrs[k]));
      });
    }
    if (Array.isArray(children)) {
      children.forEach(function (c) {
        if (c) {
          node.appendChild(c);
        }
      });
    }
    return node;
  }

  function createCheckIcon(size) {
    return svgEl('svg', {
      width: size || 26,
      height: size || 26,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2.4',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('polyline', { points: '20 6 9 17 4 12' })
    ]);
  }

  function createPinIcon(size) {
    return svgEl('svg', {
      width: size || 18,
      height: size || 18,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('path', { d: 'M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z' }),
      svgEl('circle', { cx: '12', cy: '10', r: '3' })
    ]);
  }

  function createLocateIcon(size) {
    return svgEl('svg', {
      width: size || 16,
      height: size || 16,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('circle', { cx: '12', cy: '12', r: '7' }),
      svgEl('circle', { cx: '12', cy: '12', r: '2' }),
      svgEl('line', { x1: '12', y1: '2', x2: '12', y2: '5' }),
      svgEl('line', { x1: '12', y1: '19', x2: '12', y2: '22' }),
      svgEl('line', { x1: '2', y1: '12', x2: '5', y2: '12' }),
      svgEl('line', { x1: '19', y1: '12', x2: '22', y2: '12' })
    ]);
  }

  function formatMeetingTime(isoString, timeSlot) {
    var slotLabel = TIME_SLOT_LABELS[timeSlot] || '';
    if (!isoString) {
      return slotLabel;
    }
    var date = new Date(isoString);
    if (Number.isNaN(date.getTime())) {
      return slotLabel;
    }
    var weekDays = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'];
    var m = date.getMonth() + 1;
    var d = date.getDate();
    var wd = weekDays[date.getDay()];
    var hh = String(date.getHours()).padStart(2, '0');
    var mm = String(date.getMinutes()).padStart(2, '0');
    return m + '月' + d + '日 ' + wd + ' ' + hh + ':' + mm + (slotLabel ? ' ' + slotLabel : '');
  }

  function budgetLabelFor(value) {
    for (var i = 0; i < BUDGET_OPTIONS.length; i += 1) {
      if (BUDGET_OPTIONS[i].value === value) {
        return BUDGET_OPTIONS[i].label;
      }
    }
    return '¥' + value + '以内';
  }

  function parseExpectedParticipants(session) {
    if (!session || session.expected_participants === null || session.expected_participants === undefined || session.expected_participants === '') {
      return null;
    }
    var parsed = Number(session.expected_participants);
    if (!Number.isInteger(parsed) || parsed < 1) {
      return null;
    }
    return parsed;
  }

  function getCapacityMeta(session) {
    var count = Number(session.participant_count) || 0;
    var maxCount = Number(session.max_participants) || 8;
    var expected = parseExpectedParticipants(session);
    var denom = expected !== null ? expected : maxCount;
    var pct = Math.max(0, Math.min(100, Math.round((count / denom) * 100)));
    var badgeText = expected !== null
      ? '已填 ' + count + ' / 预计 ' + expected + ' 人'
      : '已填 ' + count + ' 人';
    var captionText = expected !== null
      ? (count >= expected ? '人数已齐，仍可继续补填' : '按团长预计人数统计')
      : '最多支持 ' + maxCount + ' 人小局';
    return {
      count: count,
      maxCount: maxCount,
      expected: expected,
      denom: denom,
      pct: pct,
      badgeText: badgeText,
      captionText: captionText
    };
  }

  function removeStickyFooter() {
    var existing = global.document.getElementById('gp-sticky-footer');
    if (existing && existing.parentNode) {
      existing.parentNode.removeChild(existing);
    }
  }

  function buildBrandRow(subtitle) {
    return el('div', { className: 'top-brand-row' }, [
      el('div', { className: 'brand-mark' }, [
        el('span', { className: 'brand-dot', 'aria-hidden': 'true' }),
        '聚点'
      ]),
      el('span', { className: 'brand-sub', text: subtitle || '同伴快速填表' })
    ]);
  }

  function buildReceiptMasthead(shareCode) {
    var orderLabel = shareCode ? 'NO. ' + String(shareCode).toUpperCase() : 'NO. --------';
    return el('div', { className: 'receipt-masthead' }, [
      el('span', { className: 'receipt-brand' }, [
        el('span', { className: 'receipt-brand-dot', 'aria-hidden': 'true' }),
        '聚点 · GATHERPOINT'
      ]),
      el('span', { className: 'receipt-order-no', text: orderLabel })
    ]);
  }

  function buildReceiptBarcode(shareCode, footText) {
    var orderLabel = shareCode ? 'NO. ' + String(shareCode).toUpperCase() : '';
    return el('div', { className: 'receipt-barcode-wrap' }, [
      el('div', { className: 'receipt-barcode', 'aria-hidden': 'true' }),
      orderLabel ? el('div', { className: 'receipt-barcode-code', text: orderLabel }) : null,
      footText ? el('div', { className: 'receipt-barcode-foot', text: footText }) : null
    ]);
  }

  function buildSectionHeading(stepNo, titleText, optText) {
    return el('div', { className: 'receipt-section-head' }, [
      el('h2', { className: 'receipt-section-title' }, [
        el('span', { className: 'receipt-step-no', text: stepNo }),
        titleText
      ]),
      optText ? el('span', { className: 'card-title-opt', text: optText }) : null
    ]);
  }

  function buildSessionHeaderBlock(session, stampNode) {
    var cap = getCapacityMeta(session);
    var modeText = MODE_LABELS[session.mode] || '聚会';
    var timeText = formatMeetingTime(session.target_time, session.time_slot);

    var headerRow = el('div', { className: 'receipt-header-row' }, [
      el('div', { className: 'receipt-header-main' }, [
        el('h1', { className: 'page-title', text: session.title || '聚会邀约' }),
        el('div', { className: 'meta-row' }, [
          el('span', { text: session.city || '' }),
          el('span', { className: 'meta-sep', text: '·' }),
          el('span', { className: 'mono', text: timeText }),
          el('span', { className: 'meta-sep', text: '·' }),
          el('span', { text: modeText })
        ])
      ]),
      stampNode || null
    ]);

    var children = [
      buildReceiptMasthead(session.share_code),
      el('hr', { className: 'receipt-divider is-double' }),
      headerRow,
      el('div', { className: 'count-row' }, [
        el('span', { className: 'pill pill-brand tnum', text: cap.badgeText }),
        el('span', { className: 'count-caption', text: cap.captionText })
      ]),
      el('div', {
        className: 'progress-track',
        role: 'progressbar',
        'aria-valuenow': cap.count,
        'aria-valuemin': 0,
        'aria-valuemax': cap.denom
      }, [
        el('div', { className: 'progress-fill', style: 'width:' + cap.pct + '%' })
      ])
    ];

    if (Array.isArray(session.submitted_nicknames) && session.submitted_nicknames.length > 0) {
      children.push(
        el('div', {
          className: 'submitted-strip',
          text: '已提交：' + session.submitted_nicknames.join('、')
        })
      );
    }

    if (session.has_draft_plans) {
      children.push(
        el('div', { className: 'inline-banner is-warn' }, [
          el('span', { text: '团长正在微信群发方案比选，你仍可补充或修改偏好' })
        ])
      );
    }

    return el('header', null, children);
  }

  function renderConfirmationCard(root, session, saved, onEdit, onRefresh) {
    removeStickyFooter();
    root.classList.remove('has-sticky-footer');
    root.innerHTML = '';

    root.appendChild(buildBrandRow('已收到你的偏好'));

    var avoidsText = Array.isArray(saved.hard_avoid_tags) && saved.hard_avoid_tags.length > 0
      ? saved.hard_avoid_tags.map(function (t) { return ALL_LABELS[t] || t; }).join('、')
      : '无忌口';

    var prefsText = Array.isArray(saved.prefer_categories) && saved.prefer_categories.length > 0
      ? saved.prefer_categories.map(function (t) { return ALL_LABELS[t] || t; }).join('、')
      : '不限';

    var summaryRows = [
      ['昵称', saved.nickname || ''],
      ['出发地', saved.origin_name || ''],
      ['出行方式', ALL_LABELS[saved.travel_mode] || '地铁公交'],
      ['人均预算', budgetLabelFor(saved.budget_max)],
      ['饮食忌口', avoidsText],
      ['想吃品类', prefsText]
    ];

    var summaryBox = el('div', { className: 'summary-box' }, summaryRows.map(function (pair) {
      return el('div', { className: 'summary-row' }, [
        el('span', { className: 'summary-label', text: pair[0] }),
        el('span', { className: 'summary-value tnum', text: pair[1] })
      ]);
    }));

    var receipt = el('article', { className: 'receipt-paper card-enter' }, [
      el('div', { className: 'receipt-body' }, [
        buildSessionHeaderBlock(
          session,
          el('span', { className: 'receipt-stamp is-safe', text: '已收单' })
        ),
        el('hr', { className: 'receipt-divider' }),
        el('div', { className: 'receipt-status-head' }, [
          el('div', { className: 'status-circle is-safe' }, [createCheckIcon(26)]),
          el('h2', { className: 'center-card-title', text: '已提交给团长' }),
          el('p', { className: 'center-card-desc', text: '可以直接关掉网页，回微信群等团长发定案海报' })
        ]),
        summaryBox
      ]),
      el('div', { className: 'ticket-tear' }, [
        el('span', { className: 'ticket-tear-label', text: '✂ 副联票根' })
      ]),
      el('div', { className: 'ticket-stub' }, [
        el('p', { className: 'stub-note', text: '已保留你的填写凭条，定案前随时可回来修改' }),
        buildReceiptBarcode(session.share_code, 'PRE-ORDER STUB'),
        el('div', { className: 'btn-row' }, [
          el('button', {
            type: 'button',
            className: 'btn btn-secondary btn-flex-main',
            text: '修改刚才的填写',
            onClick: onEdit
          })
        ]),
        typeof onRefresh === 'function'
          ? el('div', { style: 'margin-top:4px;text-align:center' }, [
            el('button', {
              type: 'button',
              className: 'refresh-text-btn',
              text: '刷新看看是否已定案',
              onClick: onRefresh
            })
          ])
          : null
      ])
    ]);

    root.appendChild(receipt);
    global.scrollTo(0, 0);
  }

  function render(root, session, onRefresh) {
    var api = global.GPApi;
    var shareCode = session.share_code;
    var saved = api.getSavedSubmission(shareCode);
    var isEditing = false;

    function buildDefaultState() {
      var initialBudget = 120;
      if (saved && typeof saved.budget_max === 'number') {
        initialBudget = saved.budget_max;
      }
      var savedPrefs = saved && Array.isArray(saved.prefer_categories) ? saved.prefer_categories.slice() : [];
      var hasHiddenPref = savedPrefs.some(function (code) {
        return MORE_CATEGORIES.some(function (m) { return m.value === code; });
      });

      return {
        nickname: saved && saved.nickname ? String(saved.nickname) : '',
        origin: saved && saved.origin_name && typeof saved.origin_gcj02_lat === 'number' && typeof saved.origin_gcj02_lng === 'number'
          ? {
            name: String(saved.origin_name),
            address: saved.origin_address ? String(saved.origin_address) : '',
            district: saved.origin_district ? String(saved.origin_district) : '',
            gcj02_lat: saved.origin_gcj02_lat,
            gcj02_lng: saved.origin_gcj02_lng
          }
          : null,
        travel_mode: saved && saved.travel_mode ? String(saved.travel_mode) : 'TRANSIT',
        budget_max: initialBudget,
        hard_avoid_tags: saved && Array.isArray(saved.hard_avoid_tags) ? saved.hard_avoid_tags.slice() : [],
        prefer_categories: savedPrefs,
        showMoreCategories: hasHiddenPref,
        searchKeyword: '',
        searchResults: null,
        searchError: '',
        searching: false,
        submitting: false
      };
    }

    var state = buildDefaultState();

    function showFormView() {
      removeStickyFooter();
      root.classList.add('has-sticky-footer');
      root.innerHTML = '';

      var maxCount = Number(session.max_participants) || 8;
      var isFullForNewUser = !saved && Number(session.participant_count) >= maxCount;

      root.appendChild(buildBrandRow(isEditing ? '修改我的填写' : '同伴快速填表'));

      var errorSlot = el('div', { className: 'form-error-slot', role: 'alert' });

      function setFormError(msg) {
        errorSlot.innerHTML = '';
        if (msg) {
          errorSlot.appendChild(
            el('div', { className: 'inline-banner is-danger', style: 'margin-top:0' }, [
              el('span', { text: msg })
            ])
          );
        }
      }

      var headerStamp = isFullForNewUser
        ? el('span', { className: 'receipt-stamp is-danger', text: '已满座' })
        : (isEditing
          ? el('span', { className: 'receipt-stamp is-brand', text: '修改中' })
          : el('span', { className: 'receipt-stamp is-brand', text: '待出单' }));

      var headerBlock = buildSessionHeaderBlock(session, headerStamp);

      var submittedListText = Array.isArray(session.submitted_nicknames) && session.submitted_nicknames.length > 0
        ? '已提交：' + session.submitted_nicknames.join('、')
        : '';

      var fullBanner = isFullForNewUser
        ? el('div', { className: 'full-capacity-box', role: 'status' }, [
          el('p', { className: 'full-capacity-title', text: '本局已满座（' + maxCount + ' / ' + maxCount + ' 人）' }),
          el('p', { className: 'full-capacity-desc', text: '暂时无法继续填表，请联系团长调整人数或等待定案通知。' }),
          submittedListText
            ? el('p', { className: 'full-capacity-desc', style: 'margin-top:6px;font-weight:600;color:var(--text-primary)', text: submittedListText })
            : null
        ])
        : null;

      // Live tear-off confirmation stub updater (declared early so all controls can call it)
      var liveStubHost = el('div', { className: 'receipt-kv-list' });

      function makeLiveRow(label, value, isPlaceholder) {
        return el('div', { className: 'receipt-kv-row' }, [
          el('span', { className: 'receipt-kv-label', text: label }),
          el('span', {
            className: 'receipt-kv-value mono' + (isPlaceholder ? ' is-placeholder' : ''),
            text: value
          })
        ]);
      }

      function renderLiveStub() {
        liveStubHost.innerHTML = '';
        var nickText = state.nickname ? state.nickname : '未填写';
        var originText = state.origin && state.origin.name ? state.origin.name : '未选择';
        var modeText = ALL_LABELS[state.travel_mode] || '地铁公交';
        var budgetText = budgetLabelFor(state.budget_max);
        var avoidsText = state.hard_avoid_tags.length > 0
          ? state.hard_avoid_tags.map(function (t) { return ALL_LABELS[t] || t; }).join('、')
          : '无忌口';
        var prefsText = state.prefer_categories.length > 0
          ? state.prefer_categories.map(function (t) { return ALL_LABELS[t] || t; }).join('、')
          : '不限';

        liveStubHost.appendChild(makeLiveRow('昵称', nickText, !state.nickname));
        liveStubHost.appendChild(makeLiveRow('出发地', originText, !(state.origin && state.origin.name)));
        liveStubHost.appendChild(makeLiveRow('出行方式', modeText, false));
        liveStubHost.appendChild(makeLiveRow('人均预算', budgetText, false));
        liveStubHost.appendChild(makeLiveRow('饮食忌口', avoidsText, state.hard_avoid_tags.length === 0));
        liveStubHost.appendChild(makeLiveRow('想吃品类', prefsText, state.prefer_categories.length === 0));
      }

      function buildOrderOption(labelText, opts) {
        var isSelected = Boolean(opts.selected);
        var attrs = {
          type: 'button',
          className: 'order-option'
            + (opts.extraClass ? ' ' + opts.extraClass : '')
            + (isSelected ? ' is-selected' : ''),
          disabled: Boolean(opts.disabled),
          onClick: opts.onClick
        };
        if (opts.role) {
          attrs.role = opts.role;
          attrs['aria-checked'] = isSelected ? 'true' : 'false';
        } else {
          attrs['aria-pressed'] = isSelected ? 'true' : 'false';
        }
        return el('button', attrs, [
          el('span', { className: 'order-option-label', text: labelText })
        ]);
      }

      // Section 01: Nickname
      var nicknameInput = el('input', {
        id: 'gp-nickname',
        type: 'text',
        className: 'field-input',
        placeholder: '如：阿明',
        maxlength: 24,
        autocomplete: 'nickname',
        value: state.nickname,
        disabled: isFullForNewUser,
        'aria-label': '你的昵称'
      });
      nicknameInput.addEventListener('input', function () {
        state.nickname = nicknameInput.value.trim();
        renderLiveStub();
      });
      nicknameInput.addEventListener('change', function () {
        state.nickname = nicknameInput.value.trim();
        renderLiveStub();
      });
      nicknameInput.addEventListener('blur', function () {
        state.nickname = nicknameInput.value.trim();
        renderLiveStub();
      });

      var nicknameSection = el('section', { className: 'receipt-section is-first', id: 'card-nickname' }, [
        buildSectionHeading('01', '你的昵称'),
        nicknameInput
      ]);

      // Section 02: Origin (locate current position + recent origins + manual search)
      var originSection = el('section', { className: 'receipt-section', id: 'card-origin' });
      var originSelectedHost = el('div');
      var recentOrigins = api.getRecentOrigins(session.city);
      var recentChipsHost = el('div', { className: 'order-chip-wrap' });
      var searchResultsHost = el('div', { className: 'search-results' });

      var searchInput = el('input', {
        id: 'gp-origin-input',
        type: 'search',
        className: 'field-input',
        placeholder: '搜你的小区、学校、公司或地铁站',
        maxlength: 64,
        enterkeyhint: 'search',
        value: state.searchKeyword,
        disabled: isFullForNewUser,
        'aria-label': '搜索出发地'
      });

      var searchBtn = el('button', {
        type: 'button',
        className: 'search-submit-btn',
        text: '搜索',
        disabled: isFullForNewUser
      });

      function sameOrigin(a, b) {
        if (!a || !b) {
          return false;
        }
        return (
          a.name === b.name &&
          Math.abs(Number(a.gcj02_lat) - Number(b.gcj02_lat)) < 1e-6 &&
          Math.abs(Number(a.gcj02_lng) - Number(b.gcj02_lng)) < 1e-6
        );
      }

      function applySelectedOrigin(item, options) {
        if (isFullForNewUser) {
          return;
        }
        var skipRecentSave = Boolean(options && options.skipRecentSave);
        state.origin = {
          name: item.name,
          address: item.address || '',
          district: item.district || '',
          gcj02_lat: Number(item.gcj02_lat),
          gcj02_lng: Number(item.gcj02_lng)
        };
        if (!skipRecentSave) {
          api.saveRecentOrigin(session.city, state.origin);
        }
        originSection.classList.remove('is-error-highlight');
        setFormError('');
        renderOriginSelected();
        renderRecentChips();
        renderSearchResults();
        renderLiveStub();
      }

      var locateStatusHost = el('div', { className: 'locate-status-slot', role: 'status', 'aria-live': 'polite' });
      var locateLabelSpan = el('span', { text: '定位当前位置' });
      var locateBtn = el('button', {
        type: 'button',
        id: 'gp-locate-btn',
        className: 'origin-locate-btn',
        disabled: isFullForNewUser
      }, [
        createLocateIcon(16),
        locateLabelSpan
      ]);
      var locating = false;

      function setLocateStatus(msg, isInfo) {
        locateStatusHost.innerHTML = '';
        if (!msg) {
          return;
        }
        locateStatusHost.appendChild(
          el('p', {
            className: 'locate-tip' + (isInfo ? ' is-info' : ''),
            text: msg
          })
        );
      }

      function normalizeCityName(name) {
        return String(name || '').trim().replace(/市$/, '');
      }

      function resetLocateBtn() {
        locating = false;
        locateBtn.disabled = isFullForNewUser;
        locateLabelSpan.textContent = '定位当前位置';
      }

      function runLocate() {
        if (isFullForNewUser || locating) {
          return;
        }
        setLocateStatus('');
        var hasGeo = Boolean(
          global.navigator &&
          global.navigator.geolocation &&
          typeof global.navigator.geolocation.getCurrentPosition === 'function'
        );
        if (!global.isSecureContext || !hasGeo) {
          setLocateStatus('当前链接未启用安全定位，请直接搜索你的出发地', false);
          return;
        }

        locating = true;
        locateBtn.disabled = true;
        locateLabelSpan.textContent = '定位中…';

        global.navigator.geolocation.getCurrentPosition(
          function (pos) {
            var coords = pos && pos.coords;
            if (!coords || !Number.isFinite(coords.latitude) || !Number.isFinite(coords.longitude)) {
              resetLocateBtn();
              setLocateStatus('暂时没获取到位置，请直接搜索你的出发地', false);
              return;
            }
            var converted = api.wgs84ToChinaCoords(coords.latitude, coords.longitude);
            if (converted.outOfChina) {
              resetLocateBtn();
              setLocateStatus('当前定位不在国内范围，请直接搜索你的出发地', false);
              return;
            }
            api.reverseGeocode(shareCode, converted.lat, converted.lng, session.city).then(
              function (resp) {
                resetLocateBtn();
                var cand = resp && resp.candidate;
                if (!cand || !Number.isFinite(Number(cand.gcj02_lat)) || !Number.isFinite(Number(cand.gcj02_lng))) {
                  setLocateStatus('暂时没解析出地点名称，请直接搜索你的出发地', false);
                  return;
                }
                var locCity = typeof cand.city === 'string' ? cand.city.trim() : '';
                var normLoc = normalizeCityName(locCity);
                var normSess = normalizeCityName(session.city);
                var isDifferentCity = Boolean(normLoc && normSess && normLoc !== normSess);

                applySelectedOrigin({
                  name: cand.name || '当前位置',
                  address: cand.address || '',
                  district: cand.district || '',
                  gcj02_lat: Number(cand.gcj02_lat),
                  gcj02_lng: Number(cand.gcj02_lng)
                }, { skipRecentSave: isDifferentCity });

                if (isDifferentCity) {
                  setLocateStatus('检测到当前位于' + locCity + '，如与本局城市不同请手动搜索出发地', false);
                } else {
                  setLocateStatus('已定位到：' + (cand.name || '当前位置'), true);
                  api.showToast('已定位：' + (cand.name || '当前位置'));
                }
              },
              function () {
                resetLocateBtn();
                setLocateStatus('暂时无法识别当前位置，请直接搜索你的出发地', false);
              }
            );
          },
          function (err) {
            resetLocateBtn();
            var code = err && err.code;
            if (code === 1) {
              setLocateStatus('定位权限未开启，请直接搜索你的出发地', false);
            } else if (code === 3) {
              setLocateStatus('定位超时了，请直接搜索你的出发地', false);
            } else {
              setLocateStatus('暂时没获取到位置，请直接搜索你的出发地', false);
            }
          },
          { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 }
        );
      }

      locateBtn.addEventListener('click', runLocate);

      function clearSelectedOrigin() {
        if (isFullForNewUser) {
          return;
        }
        state.origin = null;
        state.searchKeyword = '';
        state.searchError = '';
        state.searchResults = null;
        searchInput.value = '';
        setLocateStatus('');
        renderOriginSelected();
        renderRecentChips();
        renderSearchResults();
        renderLiveStub();
        searchInput.focus();
      }

      function renderOriginSelected() {
        originSelectedHost.innerHTML = '';
        if (!state.origin) {
          return;
        }
        var subText = [state.origin.district, state.origin.address].filter(Boolean).join(' · ');
        originSelectedHost.appendChild(
          el('div', { className: 'origin-selected-box' }, [
            el('span', { className: 'origin-selected-icon' }, [createPinIcon(18)]),
            el('div', { className: 'origin-selected-info' }, [
              el('div', { className: 'origin-selected-name', text: '已选：' + state.origin.name }),
              subText ? el('div', { className: 'origin-selected-sub', text: subText }) : null
            ]),
            el('button', {
              type: 'button',
              className: 'origin-change-btn',
              text: '换一个',
              disabled: isFullForNewUser,
              onClick: clearSelectedOrigin
            })
          ])
        );
      }

      function renderRecentChips() {
        recentChipsHost.innerHTML = '';
        if (recentOrigins.length === 0) {
          return;
        }
        recentOrigins.forEach(function (item) {
          recentChipsHost.appendChild(
            buildOrderOption(item.name, {
              selected: sameOrigin(state.origin, item),
              extraClass: 'is-recent',
              disabled: isFullForNewUser,
              onClick: function () {
                applySelectedOrigin(item);
              }
            })
          );
        });
      }

      function renderSearchResults() {
        searchResultsHost.innerHTML = '';
        if (state.searching) {
          searchResultsHost.appendChild(el('p', { className: 'helper-text', text: '正在查找附近地标…' }));
          return;
        }
        if (state.searchError) {
          searchResultsHost.appendChild(el('p', { className: 'helper-text', text: state.searchError }));
          return;
        }
        if (!Array.isArray(state.searchResults)) {
          return;
        }
        if (state.searchResults.length === 0) {
          searchResultsHost.appendChild(el('p', { className: 'helper-text', text: '没找到对应地点，换个地铁站或商圈词试试' }));
          return;
        }
        state.searchResults.forEach(function (cand) {
          var active = sameOrigin(state.origin, cand);
          var addrLine = [cand.district, cand.address].filter(Boolean).join(' · ');
          var itemBtn = el('button', {
            type: 'button',
            className: 'search-result-item' + (active ? ' is-selected' : ''),
            disabled: isFullForNewUser,
            onClick: function () {
              applySelectedOrigin(cand);
            }
          }, [
            el('span', { className: 'search-result-name', text: cand.name }),
            addrLine ? el('span', { className: 'search-result-addr', text: addrLine }) : null
          ]);
          searchResultsHost.appendChild(itemBtn);
        });
      }

      function runLandmarkSearch() {
        if (isFullForNewUser) {
          return;
        }
        var keyword = searchInput.value.trim();
        state.searchKeyword = keyword;
        if (!keyword) {
          state.searchError = '请先输入地铁站、小区或地标名称';
          state.searchResults = null;
          renderSearchResults();
          searchInput.focus();
          return;
        }
        state.searching = true;
        state.searchError = '';
        searchBtn.disabled = true;
        searchBtn.textContent = '查找中';
        renderSearchResults();

        api.searchLandmarks(shareCode, session.city, keyword).then(
          function (res) {
            state.searching = false;
            searchBtn.disabled = false;
            searchBtn.textContent = '搜索';
            state.searchResults = res && Array.isArray(res.candidates) ? res.candidates : [];
            renderSearchResults();
          },
          function (err) {
            state.searching = false;
            searchBtn.disabled = false;
            searchBtn.textContent = '搜索';
            state.searchResults = null;
            state.searchError = (err && err.message) || '地点搜索暂不可用，请稍后重试或点上方定位当前位置';
            renderSearchResults();
          }
        );
      }

      searchBtn.addEventListener('click', runLandmarkSearch);
      searchInput.addEventListener('keydown', function (ev) {
        if (ev.key === 'Enter') {
          ev.preventDefault();
          runLandmarkSearch();
        }
      });

      renderOriginSelected();
      renderRecentChips();
      renderSearchResults();

      originSection.appendChild(buildSectionHeading('02', '从哪出发'));
      originSection.appendChild(originSelectedHost);
      originSection.appendChild(el('div', { className: 'origin-locate-row' }, [locateBtn, locateStatusHost]));
      if (recentOrigins.length > 0) {
        originSection.appendChild(el('p', { className: 'section-sublabel', text: '上次常用出发地' }));
        originSection.appendChild(recentChipsHost);
      }
      originSection.appendChild(
        el('p', {
          className: 'section-sublabel' + (recentOrigins.length > 0 ? ' is-spaced' : ''),
          text: '或直接搜索你的小区、学校、公司、地铁站'
        })
      );
      originSection.appendChild(
        el('div', { className: 'search-row' }, [searchInput, searchBtn])
      );
      originSection.appendChild(searchResultsHost);

      // Section 03: Travel mode 3-column order-slip checkboxes
      var segWrap = el('div', { className: 'order-grid-3', role: 'radiogroup', 'aria-label': '出行方式' });
      function renderTravelSegments() {
        segWrap.innerHTML = '';
        TRAVEL_MODES.forEach(function (mode) {
          segWrap.appendChild(
            buildOrderOption(mode.label, {
              role: 'radio',
              selected: state.travel_mode === mode.value,
              disabled: isFullForNewUser,
              onClick: function () {
                if (isFullForNewUser) {
                  return;
                }
                state.travel_mode = mode.value;
                renderTravelSegments();
                renderLiveStub();
              }
            })
          );
        });
      }
      renderTravelSegments();

      var travelSection = el('section', { className: 'receipt-section' }, [
        buildSectionHeading('03', '怎么过去'),
        segWrap
      ]);

      // Section 04: Budget 2x2 order-slip checkboxes
      var budgetWrap = el('div', { className: 'order-grid-2', role: 'radiogroup', 'aria-label': '人均预算' });
      function renderBudgetPills() {
        budgetWrap.innerHTML = '';
        BUDGET_OPTIONS.forEach(function (opt) {
          budgetWrap.appendChild(
            buildOrderOption(opt.label, {
              role: 'radio',
              extraClass: 'tnum',
              selected: state.budget_max === opt.value,
              disabled: isFullForNewUser,
              onClick: function () {
                if (isFullForNewUser) {
                  return;
                }
                state.budget_max = opt.value;
                renderBudgetPills();
                renderLiveStub();
              }
            })
          );
        });
      }
      renderBudgetPills();

      var budgetSection = el('section', { className: 'receipt-section' }, [
        buildSectionHeading('04', '人均预算'),
        budgetWrap
      ]);

      // Section 05: 6 Hard avoid order-slip checkboxes
      var avoidWrap = el('div', { className: 'order-grid-2' });
      function toggleInList(list, value) {
        var idx = list.indexOf(value);
        if (idx >= 0) {
          list.splice(idx, 1);
        } else {
          list.push(value);
        }
      }

      function renderAvoidChips() {
        avoidWrap.innerHTML = '';
        HARD_AVOID_OPTIONS.forEach(function (opt) {
          avoidWrap.appendChild(
            buildOrderOption(opt.label, {
              selected: state.hard_avoid_tags.indexOf(opt.value) >= 0,
              disabled: isFullForNewUser,
              onClick: function () {
                if (isFullForNewUser) {
                  return;
                }
                toggleInList(state.hard_avoid_tags, opt.value);
                renderAvoidChips();
                renderLiveStub();
              }
            })
          );
        });
      }
      renderAvoidChips();

      var avoidSection = el('section', { className: 'receipt-section' }, [
        buildSectionHeading('05', '饮食忌口', '选店自动避雷'),
        avoidWrap
      ]);

      // Section 06: Top 6 categories + expandable remaining
      var topCatWrap = el('div', { className: 'order-grid-2' });
      var moreCatInner = el('div', { className: 'order-grid-2' });
      var moreCatWrap = el('div', { className: 'more-chips-wrap', hidden: !state.showMoreCategories }, [moreCatInner]);
      var expandBtn = el('button', {
        type: 'button',
        className: 'chip-expand-btn',
        disabled: isFullForNewUser,
        'aria-expanded': state.showMoreCategories ? 'true' : 'false',
        text: state.showMoreCategories ? '收起更多品类 ▴' : '展开更多品类 ▾',
        onClick: function () {
          if (isFullForNewUser) {
            return;
          }
          state.showMoreCategories = !state.showMoreCategories;
          moreCatWrap.hidden = !state.showMoreCategories;
          expandBtn.setAttribute('aria-expanded', state.showMoreCategories ? 'true' : 'false');
          expandBtn.textContent = state.showMoreCategories ? '收起更多品类 ▴' : '展开更多品类 ▾';
        }
      });

      function renderCategoryChips() {
        topCatWrap.innerHTML = '';
        TOP_CATEGORIES.forEach(function (opt) {
          topCatWrap.appendChild(
            buildOrderOption(opt.label, {
              selected: state.prefer_categories.indexOf(opt.value) >= 0,
              disabled: isFullForNewUser,
              onClick: function () {
                if (isFullForNewUser) {
                  return;
                }
                toggleInList(state.prefer_categories, opt.value);
                renderCategoryChips();
                renderLiveStub();
              }
            })
          );
        });
        moreCatInner.innerHTML = '';
        MORE_CATEGORIES.forEach(function (opt) {
          moreCatInner.appendChild(
            buildOrderOption(opt.label, {
              selected: state.prefer_categories.indexOf(opt.value) >= 0,
              disabled: isFullForNewUser,
              onClick: function () {
                if (isFullForNewUser) {
                  return;
                }
                toggleInList(state.prefer_categories, opt.value);
                renderCategoryChips();
                renderLiveStub();
              }
            })
          );
        });
      }
      renderCategoryChips();

      var prefSection = el('section', { className: 'receipt-section' }, [
        buildSectionHeading('06', '想吃品类', '可多选'),
        topCatWrap,
        moreCatWrap,
        expandBtn
      ]);

      renderLiveStub();

      var tearStub = isFullForNewUser
        ? el('div', { className: 'ticket-stub' }, [
          el('p', {
            className: 'stub-note',
            style: 'margin-bottom:0',
            text: '名额已满，请联系团长调整人数或回群等待定案通知'
          }),
          buildReceiptBarcode(shareCode, 'FULL CAPACITY · CLOSED')
        ])
        : el('div', { className: 'ticket-stub' }, [
          el('div', { className: 'live-stub-head' }, [
            el('h3', { className: 'live-stub-title', text: '已勾选明细' }),
            el('span', { className: 'live-stub-tag', text: '实时预览' })
          ]),
          liveStubHost,
          buildReceiptBarcode(shareCode, 'ORDER SLIP · DRAFT')
        ]);

      // Single continuous paper order slip with tear-off live confirmation stub
      var formReceipt = el('article', { className: 'receipt-paper card-enter' }, [
        el('div', { className: 'receipt-body' }, [
          headerBlock,
          fullBanner,
          nicknameSection,
          originSection,
          travelSection,
          budgetSection,
          avoidSection,
          prefSection,
          errorSlot
        ]),
        el('div', { className: 'ticket-tear' }, [
          el('span', {
            className: 'ticket-tear-label',
            text: isFullForNewUser ? '✂ 名额已满' : '✂ 待出票副联'
          })
        ]),
        tearStub
      ]);

      root.appendChild(formReceipt);

      // Sticky bottom submit bar
      var submitBtn = el('button', {
        type: 'button',
        className: 'btn btn-primary sticky-footer-submit',
        text: isFullForNewUser ? '本局已满座' : (isEditing ? '保存修改' : '提交给团长'),
        disabled: isFullForNewUser
      });

      function handleSubmit() {
        if (state.submitting || isFullForNewUser) {
          return;
        }
        state.nickname = nicknameInput.value.trim();
        nicknameSection.classList.remove('is-error-highlight');
        originSection.classList.remove('is-error-highlight');

        if (!state.nickname) {
          nicknameSection.classList.add('is-error-highlight');
          setFormError('先填一下你的昵称，方便团长认出你');
          nicknameSection.scrollIntoView({ behavior: 'smooth', block: 'center' });
          nicknameInput.focus();
          return;
        }
        if (!state.origin || typeof state.origin.gcj02_lat !== 'number' || typeof state.origin.gcj02_lng !== 'number') {
          originSection.classList.add('is-error-highlight');
          setFormError('请选择出发地（可点定位当前位置，或直接搜索选择）');
          originSection.scrollIntoView({ behavior: 'smooth', block: 'center' });
          return;
        }

        setFormError('');
        state.submitting = true;
        submitBtn.disabled = true;
        submitBtn.textContent = isEditing ? '保存中…' : '提交中…';

        var payload = {
          nickname: state.nickname,
          origin_name: state.origin.name,
          origin_gcj02_lat: state.origin.gcj02_lat,
          origin_gcj02_lng: state.origin.gcj02_lng,
          travel_mode: state.travel_mode,
          budget_max: state.budget_max,
          hard_avoid_tags: state.hard_avoid_tags.slice(),
          prefer_categories: state.prefer_categories.slice()
        };

        api.submitParticipant(shareCode, payload).then(
          function (res) {
            state.submitting = false;
            var savedRecord = {
              participant_id: res.participant_id,
              nickname: payload.nickname,
              origin_name: payload.origin_name,
              origin_address: state.origin.address || '',
              origin_district: state.origin.district || '',
              origin_gcj02_lat: payload.origin_gcj02_lat,
              origin_gcj02_lng: payload.origin_gcj02_lng,
              travel_mode: payload.travel_mode,
              budget_max: payload.budget_max,
              hard_avoid_tags: payload.hard_avoid_tags,
              prefer_categories: payload.prefer_categories
            };
            api.saveSubmission(shareCode, savedRecord);
            api.saveRecentOrigin(session.city, state.origin);
            saved = savedRecord;

            session.participant_count = res.participant_count;
            if (!Array.isArray(session.submitted_nicknames)) {
              session.submitted_nicknames = [];
            }
            if (session.submitted_nicknames.indexOf(payload.nickname) < 0) {
              session.submitted_nicknames.push(payload.nickname);
            }

            isEditing = false;
            api.showToast(res.updated ? '修改已保存' : '已提交给团长');
            renderConfirmationCard(
              root,
              session,
              saved,
              function () {
                isEditing = true;
                state = buildDefaultState();
                showFormView();
                global.scrollTo(0, 0);
              },
              onRefresh
            );
          },
          function (err) {
            state.submitting = false;
            submitBtn.disabled = false;
            submitBtn.textContent = isEditing ? '保存修改' : '提交给团长';
            setFormError((err && err.message) || '提交失败，请稍后重试');
            errorSlot.scrollIntoView({ behavior: 'smooth', block: 'center' });
          }
        );
      }

      submitBtn.addEventListener('click', handleSubmit);

      var footerInner = el('div', { className: 'sticky-footer-inner' }, [
        isEditing && saved
          ? el('button', {
            type: 'button',
            className: 'btn btn-secondary sticky-footer-cancel',
            text: '取消',
            onClick: function () {
              isEditing = false;
              renderConfirmationCard(
                root,
                session,
                saved,
                function () {
                  isEditing = true;
                  state = buildDefaultState();
                  showFormView();
                  global.scrollTo(0, 0);
                },
                onRefresh
              );
            }
          })
          : null,
        submitBtn
      ]);

      global.document.body.appendChild(
        el('div', { className: 'sticky-footer', id: 'gp-sticky-footer' }, [footerInner])
      );
    }

    if (saved) {
      renderConfirmationCard(
        root,
        session,
        saved,
        function () {
          isEditing = true;
          state = buildDefaultState();
          showFormView();
          global.scrollTo(0, 0);
        },
        onRefresh
      );
    } else {
      showFormView();
    }
  }

  global.GPForm = {
    render: render
  };
}(window));
