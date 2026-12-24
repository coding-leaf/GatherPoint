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
      width: size || 28,
      height: size || 28,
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

  function buildHeaderCard(session) {
    var count = Number(session.participant_count) || 0;
    var maxCount = Number(session.max_participants) || 8;
    var pct = Math.max(0, Math.min(100, Math.round((count / maxCount) * 100)));
    var modeText = MODE_LABELS[session.mode] || '聚会';
    var timeText = formatMeetingTime(session.target_time, session.time_slot);

    var cardChildren = [
      el('div', { className: 'header-top' }, [
        el('h1', { className: 'page-title', text: session.title || '聚会邀约' }),
        el('span', { className: 'pill pill-brand tnum', text: '已填 ' + count + ' / ' + maxCount + ' 人' })
      ]),
      el('div', { className: 'meta-row' }, [
        el('span', { text: session.city || '' }),
        el('span', { className: 'meta-sep', text: '·' }),
        el('span', { className: 'tnum', text: timeText }),
        el('span', { className: 'meta-sep', text: '·' }),
        el('span', { text: modeText })
      ]),
      el('div', { className: 'progress-track', role: 'progressbar', 'aria-valuenow': count, 'aria-valuemin': 0, 'aria-valuemax': maxCount }, [
        el('div', { className: 'progress-fill', style: 'width:' + pct + '%' })
      ])
    ];

    if (Array.isArray(session.submitted_nicknames) && session.submitted_nicknames.length > 0) {
      cardChildren.push(
        el('div', {
          className: 'submitted-strip',
          text: '已提交：' + session.submitted_nicknames.join('、')
        })
      );
    }

    if (session.has_draft_plans) {
      cardChildren.push(
        el('div', { className: 'inline-banner is-warn' }, [
          el('span', { text: '团长正在微信群发方案比选，你仍可补充或修改偏好' })
        ])
      );
    }

    return el('section', { className: 'card card-enter' }, cardChildren);
  }

  function renderConfirmationCard(root, session, saved, onEdit, onRefresh) {
    removeStickyFooter();
    root.classList.remove('has-sticky-footer');
    root.innerHTML = '';

    root.appendChild(buildBrandRow('已收到你的偏好'));
    root.appendChild(buildHeaderCard(session));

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

    var circle = el('div', { className: 'status-circle is-safe' }, [createCheckIcon(28)]);
    var confirmCard = el('section', { className: 'card center-card card-enter' }, [
      circle,
      el('h2', { className: 'center-card-title', text: '已提交给团长' }),
      el('p', { className: 'center-card-desc', text: '可以直接关掉网页，回微信群等团长发定案海报' }),
      summaryBox,
      el('div', { className: 'btn-row' }, [
        el('button', {
          type: 'button',
          className: 'btn btn-secondary btn-flex-main',
          text: '修改刚才的填写',
          onClick: onEdit
        })
      ]),
      typeof onRefresh === 'function'
        ? el('div', { style: 'margin-top:4px' }, [
          el('button', {
            type: 'button',
            className: 'refresh-text-btn',
            text: '刷新看看是否已定案',
            onClick: onRefresh
          })
        ])
        : null
    ]);

    root.appendChild(confirmCard);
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

      var isFullForNewUser = !saved && Number(session.participant_count) >= Number(session.max_participants || 8);

      root.appendChild(buildBrandRow(isEditing ? '修改我的填写' : '同伴快速填表'));
      root.appendChild(buildHeaderCard(session));

      if (isFullForNewUser) {
        root.appendChild(
          el('section', { className: 'card' }, [
            el('div', { className: 'inline-banner is-warn', style: 'margin-top:0' }, [
              el('span', { text: '本局已满 8 人，请联系团长调整后再提交' })
            ])
          ])
        );
      }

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

      // Card 1: Nickname
      var nicknameInput = el('input', {
        type: 'text',
        className: 'field-input',
        placeholder: '如：阿明',
        maxlength: 24,
        autocomplete: 'nickname',
        value: state.nickname,
        'aria-label': '你的昵称'
      });
      nicknameInput.addEventListener('change', function () {
        state.nickname = nicknameInput.value.trim();
      });
      nicknameInput.addEventListener('blur', function () {
        state.nickname = nicknameInput.value.trim();
      });

      var nicknameCard = el('section', { className: 'card', id: 'card-nickname' }, [
        el('h2', { className: 'card-title' }, ['你的昵称']),
        nicknameInput
      ]);

      // Card 2: Origin (quick chips + click-to-search, NO real-time typing search, NO GPS)
      var originCard = el('section', { className: 'card', id: 'card-origin' });
      var originSelectedHost = el('div');
      var quickChipsHost = el('div', { className: 'chip-grid' });
      var searchResultsHost = el('div', { className: 'search-results' });

      var searchInput = el('input', {
        type: 'search',
        className: 'field-input',
        placeholder: '搜' + (session.city || '') + '地铁站、小区或地标',
        maxlength: 64,
        enterkeyhint: 'search',
        value: state.searchKeyword,
        'aria-label': '搜索出发地'
      });

      var searchBtn = el('button', {
        type: 'button',
        className: 'search-submit-btn',
        text: '搜索'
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
            ])
          ])
        );
      }

      function renderQuickChips() {
        quickChipsHost.innerHTML = '';
        var landmarks = Array.isArray(session.quick_landmarks) ? session.quick_landmarks.slice(0, 6) : [];
        if (landmarks.length === 0) {
          return;
        }
        landmarks.forEach(function (lm) {
          var active = sameOrigin(state.origin, lm);
          var btn = el('button', {
            type: 'button',
            className: 'chip' + (active ? ' is-active' : ''),
            'aria-pressed': active ? 'true' : 'false',
            text: lm.name,
            onClick: function () {
              state.origin = {
                name: lm.name,
                address: lm.address || '',
                district: lm.district || '',
                gcj02_lat: Number(lm.gcj02_lat),
                gcj02_lng: Number(lm.gcj02_lng)
              };
              originCard.classList.remove('is-error-highlight');
              setFormError('');
              renderOriginSelected();
              renderQuickChips();
              renderSearchResults();
            }
          });
          quickChipsHost.appendChild(btn);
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
            className: 'search-result-item' + (active ? ' is-active' : ''),
            onClick: function () {
              state.origin = {
                name: cand.name,
                address: cand.address || '',
                district: cand.district || '',
                gcj02_lat: Number(cand.gcj02_lat),
                gcj02_lng: Number(cand.gcj02_lng)
              };
              originCard.classList.remove('is-error-highlight');
              setFormError('');
              renderOriginSelected();
              renderQuickChips();
              renderSearchResults();
            }
          }, [
            el('span', { className: 'search-result-name', text: cand.name }),
            addrLine ? el('span', { className: 'search-result-addr', text: addrLine }) : null
          ]);
          searchResultsHost.appendChild(itemBtn);
        });
      }

      function runLandmarkSearch() {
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
            state.searchError = (err && err.message) || '地点搜索暂不可用，请先点选上方热门地铁站';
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
      renderQuickChips();
      renderSearchResults();

      originCard.appendChild(el('h2', { className: 'card-title' }, ['从哪出发']));
      originCard.appendChild(originSelectedHost);
      if (Array.isArray(session.quick_landmarks) && session.quick_landmarks.length > 0) {
        originCard.appendChild(el('p', { className: 'section-sublabel', text: '热门站点' }));
        originCard.appendChild(quickChipsHost);
      }
      originCard.appendChild(
        el('div', { className: 'search-row' }, [searchInput, searchBtn])
      );
      originCard.appendChild(searchResultsHost);

      // Card 3: Travel mode 3-way segmented control
      var segWrap = el('div', { className: 'segmented', role: 'radiogroup', 'aria-label': '出行方式' });
      function renderTravelSegments() {
        segWrap.innerHTML = '';
        TRAVEL_MODES.forEach(function (mode) {
          var active = state.travel_mode === mode.value;
          segWrap.appendChild(
            el('button', {
              type: 'button',
              role: 'radio',
              'aria-checked': active ? 'true' : 'false',
              className: 'seg-btn' + (active ? ' is-active' : ''),
              text: mode.label,
              onClick: function () {
                state.travel_mode = mode.value;
                renderTravelSegments();
              }
            })
          );
        });
      }
      renderTravelSegments();

      var travelCard = el('section', { className: 'card' }, [
        el('h2', { className: 'card-title' }, ['怎么过去']),
        segWrap
      ]);

      // Card 4: Budget 4 pills
      var budgetWrap = el('div', { className: 'chip-grid-2', role: 'radiogroup', 'aria-label': '人均预算' });
      function renderBudgetPills() {
        budgetWrap.innerHTML = '';
        BUDGET_OPTIONS.forEach(function (opt) {
          var active = state.budget_max === opt.value;
          budgetWrap.appendChild(
            el('button', {
              type: 'button',
              role: 'radio',
              'aria-checked': active ? 'true' : 'false',
              className: 'chip tnum' + (active ? ' is-active' : ''),
              text: opt.label,
              onClick: function () {
                state.budget_max = opt.value;
                renderBudgetPills();
              }
            })
          );
        });
      }
      renderBudgetPills();

      var budgetCard = el('section', { className: 'card' }, [
        el('h2', { className: 'card-title' }, ['人均预算']),
        budgetWrap
      ]);

      // Card 5: 6 Hard avoid chips
      var avoidWrap = el('div', { className: 'chip-grid' });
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
          var active = state.hard_avoid_tags.indexOf(opt.value) >= 0;
          avoidWrap.appendChild(
            el('button', {
              type: 'button',
              className: 'chip' + (active ? ' is-active' : ''),
              'aria-pressed': active ? 'true' : 'false',
              text: opt.label,
              onClick: function () {
                toggleInList(state.hard_avoid_tags, opt.value);
                renderAvoidChips();
              }
            })
          );
        });
      }
      renderAvoidChips();

      var avoidCard = el('section', { className: 'card' }, [
        el('h2', { className: 'card-title' }, [
          '饮食忌口',
          el('span', { className: 'card-title-opt', text: '选店自动避雷' })
        ]),
        avoidWrap
      ]);

      // Card 6: Top 6 categories + expandable remaining
      var topCatWrap = el('div', { className: 'chip-grid' });
      var moreCatInner = el('div', { className: 'chip-grid' });
      var moreCatWrap = el('div', { className: 'more-chips-wrap', hidden: !state.showMoreCategories }, [moreCatInner]);
      var expandBtn = el('button', {
        type: 'button',
        className: 'chip-expand-btn',
        'aria-expanded': state.showMoreCategories ? 'true' : 'false',
        text: state.showMoreCategories ? '收起更多品类 ▴' : '展开更多品类 ▾',
        onClick: function () {
          state.showMoreCategories = !state.showMoreCategories;
          moreCatWrap.hidden = !state.showMoreCategories;
          expandBtn.setAttribute('aria-expanded', state.showMoreCategories ? 'true' : 'false');
          expandBtn.textContent = state.showMoreCategories ? '收起更多品类 ▴' : '展开更多品类 ▾';
        }
      });

      function renderCategoryChips() {
        topCatWrap.innerHTML = '';
        TOP_CATEGORIES.forEach(function (opt) {
          var active = state.prefer_categories.indexOf(opt.value) >= 0;
          topCatWrap.appendChild(
            el('button', {
              type: 'button',
              className: 'chip' + (active ? ' is-active' : ''),
              'aria-pressed': active ? 'true' : 'false',
              text: opt.label,
              onClick: function () {
                toggleInList(state.prefer_categories, opt.value);
                renderCategoryChips();
              }
            })
          );
        });
        moreCatInner.innerHTML = '';
        MORE_CATEGORIES.forEach(function (opt) {
          var active = state.prefer_categories.indexOf(opt.value) >= 0;
          moreCatInner.appendChild(
            el('button', {
              type: 'button',
              className: 'chip' + (active ? ' is-active' : ''),
              'aria-pressed': active ? 'true' : 'false',
              text: opt.label,
              onClick: function () {
                toggleInList(state.prefer_categories, opt.value);
                renderCategoryChips();
              }
            })
          );
        });
      }
      renderCategoryChips();

      var prefCard = el('section', { className: 'card' }, [
        el('h2', { className: 'card-title' }, [
          '想吃什么',
          el('span', { className: 'card-title-opt', text: '可多选' })
        ]),
        topCatWrap,
        moreCatWrap,
        expandBtn
      ]);

      root.appendChild(nicknameCard);
      root.appendChild(originCard);
      root.appendChild(travelCard);
      root.appendChild(budgetCard);
      root.appendChild(avoidCard);
      root.appendChild(prefCard);
      root.appendChild(errorSlot);

      // Sticky bottom submit bar
      var submitBtn = el('button', {
        type: 'button',
        className: 'btn btn-primary sticky-footer-submit',
        text: isEditing ? '保存修改' : '提交给团长',
        disabled: isFullForNewUser
      });

      function handleSubmit() {
        if (state.submitting || isFullForNewUser) {
          return;
        }
        state.nickname = nicknameInput.value.trim();
        nicknameCard.classList.remove('is-error-highlight');
        originCard.classList.remove('is-error-highlight');

        if (!state.nickname) {
          nicknameCard.classList.add('is-error-highlight');
          setFormError('先填一下你的昵称，方便团长认出你');
          nicknameCard.scrollIntoView({ behavior: 'smooth', block: 'center' });
          nicknameInput.focus();
          return;
        }
        if (!state.origin || typeof state.origin.gcj02_lat !== 'number' || typeof state.origin.gcj02_lng !== 'number') {
          originCard.classList.add('is-error-highlight');
          setFormError('请选择出发地（点热门站点或搜索选择）');
          originCard.scrollIntoView({ behavior: 'smooth', block: 'center' });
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
