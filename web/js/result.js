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

  var TRAVEL_LABELS = {
    TRANSIT: '地铁公交',
    TAXI: '打车',
    DRIVING: '自驾',
    WALKING: '步行'
  };

  var CHECKIN_OPTIONS = [
    { value: 'NOT_STARTED', label: '未出发', pillClass: 'pill-muted' },
    { value: 'ON_THE_WAY', label: '在路上', pillClass: 'pill-brand' },
    { value: 'ARRIVING_SOON', label: '5分钟到', pillClass: 'pill-warn' },
    { value: 'ARRIVED', label: '已落座', pillClass: 'pill-safe' }
  ];

  var CHECKIN_META = {};
  CHECKIN_OPTIONS.forEach(function (item) {
    CHECKIN_META[item.value] = item;
  });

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

  function createCategoryIcon(categoryGroup) {
    if (categoryGroup === 'ENTERTAINMENT' || categoryGroup === 'LIGHT_SOCIAL') {
      return svgEl('svg', {
        width: 28,
        height: 28,
        viewBox: '0 0 24 24',
        fill: 'none',
        stroke: 'currentColor',
        'stroke-width': '1.9',
        'stroke-linecap': 'round',
        'stroke-linejoin': 'round',
        'aria-hidden': 'true'
      }, [
        svgEl('path', { d: 'M17 8h1a4 4 0 1 1 0 8h-1' }),
        svgEl('path', { d: 'M3 8h14v9a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4Z' }),
        svgEl('line', { x1: '6', y1: '2', x2: '6', y2: '4' }),
        svgEl('line', { x1: '10', y1: '2', x2: '10', y2: '4' }),
        svgEl('line', { x1: '14', y1: '2', x2: '14', y2: '4' })
      ]);
    }
    return svgEl('svg', {
      width: 28,
      height: 28,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '1.9',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('path', { d: 'M3 2v7c0 1.1.9 2 2 2h4a2 2 0 0 0 2-2V2' }),
      svgEl('path', { d: 'M7 2v20' }),
      svgEl('path', { d: 'M21 15V2a5 5 0 0 0-5 5v6c0 1.1.9 2 2 2h3Zm0 0v7' })
    ]);
  }

  function createPinIcon() {
    return svgEl('svg', {
      width: 15,
      height: 15,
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

  function createClockIcon() {
    return svgEl('svg', {
      width: 15,
      height: 15,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('circle', { cx: '12', cy: '12', r: '10' }),
      svgEl('polyline', { points: '12 6 12 12 16 14' })
    ]);
  }

  function createAlertIcon(size) {
    return svgEl('svg', {
      width: size || 26,
      height: size || 26,
      viewBox: '0 0 24 24',
      fill: 'none',
      stroke: 'currentColor',
      'stroke-width': '2.2',
      'stroke-linecap': 'round',
      'stroke-linejoin': 'round',
      'aria-hidden': 'true'
    }, [
      svgEl('circle', { cx: '12', cy: '12', r: '10' }),
      svgEl('line', { x1: '12', y1: '8', x2: '12', y2: '12' }),
      svgEl('line', { x1: '12', y1: '16', x2: '12.01', y2: '16' })
    ]);
  }

  function safeSharedPhotoPath(raw) {
    if (typeof raw !== 'string') {
      return '';
    }
    var trimmed = raw.trim();
    if (/^\/api\/v1\/public\/photos\/[A-Za-z0-9_-]{32,64}$/.test(trimmed)) {
      return trimmed;
    }
    return '';
  }

  function openPhotoLightbox(photoUrl, caption) {
    var existing = global.document.getElementById('gp-photo-lightbox');
    if (existing && existing.parentNode) {
      existing.parentNode.removeChild(existing);
    }

    function closeLightbox() {
      var node = global.document.getElementById('gp-photo-lightbox');
      if (node && node.parentNode) {
        node.parentNode.removeChild(node);
      }
    }

    var dialog = el('div', {
      id: 'gp-photo-lightbox',
      className: 'photo-lightbox',
      role: 'dialog',
      'aria-modal': 'true',
      'aria-label': '查看聚会合照',
      onClick: function (ev) {
        if (ev.target === dialog) {
          closeLightbox();
        }
      }
    }, [
      el('div', { className: 'photo-lightbox-inner' }, [
        el('img', {
          src: photoUrl,
          alt: caption || '聚会合照',
          className: 'photo-lightbox-img'
        }),
        caption
          ? el('div', { className: 'photo-lightbox-caption', text: caption })
          : null,
        el('div', { className: 'photo-lightbox-actions' }, [
          el('a', {
            href: photoUrl,
            target: '_blank',
            rel: 'noopener noreferrer',
            className: 'btn btn-secondary btn-flex-main',
            text: '查看原图'
          }),
          el('button', {
            type: 'button',
            className: 'btn btn-primary btn-flex-sub',
            text: '关闭',
            onClick: closeLightbox
          })
        ])
      ])
    ]);

    global.document.body.appendChild(dialog);
  }

  function buildSharedAlbumCard(photos) {
    var safeItems = [];
    if (Array.isArray(photos)) {
      photos.forEach(function (item) {
        if (!item) {
          return;
        }
        var safeUrl = safeSharedPhotoPath(item.url);
        if (safeUrl) {
          safeItems.push({
            url: safeUrl,
            caption: typeof item.caption === 'string' ? item.caption.trim() : ''
          });
        }
      });
    }
    if (safeItems.length === 0) {
      return null;
    }

    var grid = el('div', { className: 'shared-album-grid' });
    safeItems.forEach(function (photo, idx) {
      var altText = photo.caption || ('聚会合照 ' + (idx + 1));
      var thumbBtn = el('button', {
        type: 'button',
        className: 'shared-album-item',
        'aria-label': '查看大图：' + altText,
        onClick: function () {
          openPhotoLightbox(photo.url, photo.caption);
        }
      }, [
        el('img', {
          src: photo.url,
          alt: altText,
          loading: 'lazy',
          className: 'shared-album-img'
        }),
        photo.caption
          ? el('span', { className: 'shared-album-caption', text: photo.caption })
          : null
      ]);
      grid.appendChild(thumbBtn);
    });

    return el('section', { className: 'card card-enter' }, [
      el('div', { className: 'header-top', style: 'align-items:center;margin-bottom:10px' }, [
        el('h2', { className: 'card-title', style: 'margin-bottom:0' }, ['本场聚会合照']),
        el('span', { className: 'pill pill-brand tnum', text: safeItems.length + ' 张' })
      ]),
      el('div', { className: 'submitted-strip', style: 'margin-top:0;margin-bottom:10px', text: '点开可查看大图或长按保存' }),
      grid
    ]);
  }

  function safeExternalUri(raw) {
    if (typeof raw !== 'string') {
      return '';
    }
    var trimmed = raw.trim();
    if (/^(https?:|amapuri:|androidamap:|iosamap:|tel:)/i.test(trimmed)) {
      return trimmed;
    }
    return '';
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

  function formatShortTime(isoString) {
    if (!isoString) {
      return '';
    }
    var date = new Date(isoString);
    if (Number.isNaN(date.getTime())) {
      return '';
    }
    return String(date.getHours()).padStart(2, '0') + ':' + String(date.getMinutes()).padStart(2, '0');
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
      el('span', { className: 'brand-sub', text: subtitle })
    ]);
  }

  function buildVenueThumbnail(poi) {
    var box = el('div', { className: 'venue-thumb' });
    var photos = poi && Array.isArray(poi.photo_urls)
      ? poi.photo_urls.filter(function (u) { return /^https?:\/\//i.test(String(u || '').trim()); })
      : [];
    if (photos.length > 0) {
      var img = el('img', {
        src: photos[0],
        alt: poi.name || '商家封面',
        loading: 'lazy'
      });
      img.addEventListener('error', function () {
        box.innerHTML = '';
        box.appendChild(createCategoryIcon(poi.category_group));
      });
      box.appendChild(img);
    } else {
      box.appendChild(createCategoryIcon(poi ? poi.category_group : 'DINING'));
    }
    return box;
  }

  function buildVenueCard(poi, stopLabel, extraPills) {
    var hasAvgCost = poi.avg_cost !== null && poi.avg_cost !== undefined && !Number.isNaN(Number(poi.avg_cost));
    var costPill = hasAvgCost
      ? el('span', { className: 'pill pill-neutral tnum', text: '¥' + Math.round(Number(poi.avg_cost)) + '/人' })
      : el('span', { className: 'pill pill-muted', text: '人均待定' });

    var ratingPill = poi.rating !== null && poi.rating !== undefined && Number(poi.rating) > 0
      ? el('span', { className: 'pill pill-brand tnum', text: Number(poi.rating).toFixed(1) + '分' })
      : null;

    var openTimeRaw = typeof poi.opentime_display === 'string' ? poi.opentime_display.trim() : '';
    var openTimeText = openTimeRaw && openTimeRaw !== '暂无' && openTimeRaw !== '未知'
      ? openTimeRaw
      : '营业时间建议致电确认';

    var addrParts = [];
    if (poi.address) {
      addrParts.push(poi.address);
    }
    if (poi.floor_display && (!poi.address || poi.address.indexOf(poi.floor_display) < 0)) {
      addrParts.push(poi.floor_display);
    }
    var addrText = addrParts.join(' · ') || '地址以高德导航为准';

    var navUri = safeExternalUri(poi.amap_nav_uri);
    var telUri = poi.tel ? safeExternalUri('tel:' + String(poi.tel).split(/[;,\/]/)[0].trim()) : '';

    var headerPills = [el('span', { className: 'pill pill-neutral', text: stopLabel })];
    if (Array.isArray(extraPills)) {
      extraPills.forEach(function (p) {
        if (p) {
          headerPills.push(p);
        }
      });
    }

    var actionRow = el('div', { className: 'btn-row' }, [
      navUri
        ? el('a', {
          href: navUri,
          className: 'btn btn-primary btn-flex-main',
          rel: 'noopener noreferrer',
          text: '一键高德导航'
        })
        : el('button', {
          type: 'button',
          className: 'btn btn-secondary btn-flex-main',
          disabled: true,
          text: '暂无导航链接'
        }),
      telUri
        ? el('a', {
          href: telUri,
          className: 'btn btn-secondary btn-flex-sub',
          text: '致电商家'
        })
        : null
    ]);

    return el('section', { className: 'card card-enter' }, [
      el('div', { className: 'venue-stop-header' }, headerPills),
      el('div', { className: 'venue-main' }, [
        buildVenueThumbnail(poi),
        el('div', { className: 'venue-info' }, [
          el('h2', { className: 'venue-name', text: poi.name || '聚会地点' }),
          el('div', { className: 'venue-badges' }, [ratingPill, costPill])
        ])
      ]),
      el('p', { className: 'venue-detail-line' }, [
        createPinIcon(),
        el('span', { text: addrText })
      ]),
      el('p', { className: 'venue-detail-line' }, [
        createClockIcon(),
        el('span', { className: 'tnum', text: openTimeText })
      ]),
      actionRow
    ]);
  }

  function renderCheckinBoardList(container, checkins) {
    container.innerHTML = '';
    if (!Array.isArray(checkins) || checkins.length === 0) {
      container.appendChild(
        el('p', { className: 'helper-text', text: '还没有人更新状态，出发前点一下通知大家' })
      );
      return;
    }
    checkins.forEach(function (item) {
      var meta = CHECKIN_META[item.status] || CHECKIN_OPTIONS[0];
      container.appendChild(
        el('div', { className: 'checkin-board-item' }, [
          el('div', { className: 'checkin-board-left' }, [
            el('div', { className: 'checkin-board-top' }, [
              el('span', { className: 'checkin-board-name', text: item.nickname || '' }),
              el('span', { className: 'pill ' + meta.pillClass, text: meta.label })
            ]),
            item.seat_note
              ? el('div', { className: 'checkin-board-note', text: '桌号/备注：' + item.seat_note })
              : null
          ]),
          el('span', { className: 'checkin-board-time tnum', text: formatShortTime(item.updated_at) })
        ])
      );
    });
  }

  function renderStateCard(root, opts) {
    removeStickyFooter();
    root.classList.remove('has-sticky-footer');
    root.innerHTML = '';
    root.appendChild(buildBrandRow(opts.subtitle || '聚点'));
    root.appendChild(
      el('section', { className: 'card center-card card-enter' }, [
        el('div', { className: 'status-circle ' + (opts.circleClass || 'is-warn') }, [createAlertIcon(26)]),
        el('h1', { className: 'center-card-title', text: opts.title }),
        el('p', { className: 'center-card-desc', text: opts.desc }),
        opts.actionLabel && typeof opts.onAction === 'function'
          ? el('div', { className: 'btn-row', style: 'margin-top:20px' }, [
            el('button', {
              type: 'button',
              className: 'btn btn-primary',
              text: opts.actionLabel,
              onClick: opts.onAction
            })
          ])
          : null
      ])
    );
  }

  function render(root, session, onRefresh) {
    var api = global.GPApi;
    var shareCode = session.share_code;
    var isCompleted = session.status === 'COMPLETED';
    var plan = session.confirmed_plan;

    removeStickyFooter();
    root.classList.remove('has-sticky-footer');
    root.innerHTML = '';

    root.appendChild(buildBrandRow(isCompleted ? '只读回顾' : '定案与导航'));

    if (!plan) {
      renderStateCard(root, {
        subtitle: isCompleted ? '已结束' : '已定案',
        circleClass: 'is-warn',
        title: '暂未同步到定案详情',
        desc: '稍等片刻后刷新重试，或回微信群查看团长发的海报',
        actionLabel: '重新加载',
        onAction: onRefresh
      });
      return;
    }

    var savedSubmission = api.getSavedSubmission(shareCode);
    var savedCheckin = api.getSavedCheckin(shareCode);
    var preferredNickname = (savedCheckin && savedCheckin.nickname) || (savedSubmission && savedSubmission.nickname) || '';

    // Top summary card
    var statusPill = isCompleted
      ? el('span', { className: 'pill pill-neutral', text: '已结束 · 只读回顾' })
      : el('span', { className: 'pill pill-safe', text: '已定案' });

    var summaryBadges = [];
    if (plan.weather_summary) {
      summaryBadges.push(
        el('span', {
          className: 'pill ' + (plan.weather_is_rainy ? 'pill-warn' : 'pill-neutral'),
          text: plan.weather_summary
        })
      );
    }
    if (plan.total_cost_display) {
      summaryBadges.push(
        el('span', { className: 'pill pill-muted tnum', text: plan.total_cost_display })
      );
    }

    var headerCard = el('section', { className: 'card card-enter' }, [
      el('div', { className: 'header-top' }, [
        el('h1', { className: 'page-title', text: session.title || '聚会定案' }),
        statusPill
      ]),
      el('div', { className: 'meta-row' }, [
        el('span', { text: plan.hub_name || session.city || '' }),
        el('span', { className: 'meta-sep', text: '·' }),
        el('span', { className: 'tnum', text: formatMeetingTime(session.target_time, session.time_slot) }),
        el('span', { className: 'meta-sep', text: '·' }),
        el('span', { text: MODE_LABELS[session.mode] || '聚会' })
      ]),
      summaryBadges.length > 0
        ? el('div', { className: 'venue-badges', style: 'margin-top:10px' }, summaryBadges)
        : null
    ]);
    root.appendChild(headerCard);

    // Venue card 1: Dining
    var diningExtraPills = [];
    if (plan.same_mall_complex) {
      diningExtraPills.push(el('span', { className: 'pill pill-safe', text: '同楼零淋雨' }));
    }
    root.appendChild(buildVenueCard(plan.dining_poi, '第一站 · 正餐', diningExtraPills));

    // Venue card 2: Optional After-party
    if (plan.after_poi) {
      var afterExtraPills = [];
      if (plan.same_mall_complex) {
        afterExtraPills.push(el('span', { className: 'pill pill-safe', text: '同楼零淋雨' }));
      } else if (typeof plan.walk_seconds_between === 'number' && plan.walk_seconds_between > 0) {
        var walkMins = Math.max(1, Math.round(plan.walk_seconds_between / 60));
        afterExtraPills.push(el('span', { className: 'pill pill-neutral tnum', text: '步行约 ' + walkMins + ' 分钟' }));
      }
      root.appendChild(buildVenueCard(plan.after_poi, '第二站 · 续摊', afterExtraPills));
    }

    // Commute & carpool card
    var commutes = Array.isArray(plan.member_commutes) ? plan.member_commutes : [];
    var carpoolHints = Array.isArray(plan.carpool_hints) ? plan.carpool_hints : [];
    if (commutes.length > 0 || carpoolHints.length > 0) {
      var commuteCard = el('section', { className: 'card card-enter' }, [
        el('h2', { className: 'card-title' }, ['大家怎么去'])
      ]);

      var personalCommute = null;
      if (preferredNickname) {
        for (var i = 0; i < commutes.length; i += 1) {
          if (commutes[i].nickname === preferredNickname) {
            personalCommute = commutes[i];
            break;
          }
        }
      }

      if (personalCommute) {
        commuteCard.appendChild(
          el('div', { className: 'commute-highlight' }, [
            el('div', null, [
              el('div', { className: 'commute-highlight-label', text: '你的预估路程' }),
              el('div', {
                className: 'commute-highlight-main',
                text: personalCommute.nickname + ' · ' + (TRAVEL_LABELS[personalCommute.travel_mode] || '')
              })
            ]),
            el('span', {
              className: 'commute-highlight-time tnum',
              text: personalCommute.duration_minutes + '分钟'
            })
          ])
        );
      }

      if (commutes.length > 0) {
        var list = el('div', { className: 'commute-list' });
        commutes.forEach(function (mc) {
          if (personalCommute && mc.nickname === personalCommute.nickname) {
            return;
          }
          list.appendChild(
            el('div', { className: 'commute-row' }, [
              el('span', { className: 'commute-name', text: mc.nickname }),
              el('div', { className: 'commute-meta' }, [
                el('span', { text: TRAVEL_LABELS[mc.travel_mode] || '' }),
                el('span', { className: 'commute-mins tnum', text: mc.duration_minutes + '分钟' })
              ])
            ])
          );
        });
        if (list.childNodes.length > 0) {
          commuteCard.appendChild(list);
        }
      }

      if (carpoolHints.length > 0) {
        commuteCard.appendChild(
          el('div', { className: 'carpool-list' }, carpoolHints.map(function (hint) {
            return el('div', { className: 'carpool-item', text: hint.message });
          }))
        );
      }

      root.appendChild(commuteCard);
    }

    // Shared party photo album (visible in both CONFIRMED and COMPLETED)
    var sharedAlbumCard = buildSharedAlbumCard(session.shared_photos);
    if (sharedAlbumCard) {
      root.appendChild(sharedAlbumCard);
    }

    // Check-in section: interactive ONLY in CONFIRMED, read-only recap (or omitted) in COMPLETED
    var initialCheckins = Array.isArray(session.checkins) ? session.checkins : [];

    if (isCompleted) {
      if (initialCheckins.length > 0) {
        var recapBoard = el('div', { className: 'checkin-board', style: 'margin-top:0;padding-top:0;border-top:none' });
        renderCheckinBoardList(recapBoard, initialCheckins);
        root.appendChild(
          el('section', { className: 'card card-enter' }, [
            el('h2', { className: 'card-title' }, ['当日到达记录']),
            recapBoard
          ])
        );
      }
      return;
    }

    // CONFIRMED interactive 4-state check-in + 40-char table note
    var selectedStatus = (savedCheckin && savedCheckin.status) || 'ON_THE_WAY';
    var boardContainer = el('div', { className: 'checkin-board' });
    renderCheckinBoardList(boardContainer, initialCheckins);

    var errorSlot = el('div', { className: 'form-error-slot', style: 'margin-top:10px;margin-bottom:0' });
    function setCheckinError(msg) {
      errorSlot.innerHTML = '';
      if (msg) {
        errorSlot.appendChild(
          el('div', { className: 'inline-banner is-danger', style: 'margin-top:0' }, [
            el('span', { text: msg })
          ])
        );
      }
    }

    var pillRow = el('div', { className: 'checkin-grid', role: 'radiogroup', 'aria-label': '到场状态' });
    function renderCheckinPills() {
      pillRow.innerHTML = '';
      CHECKIN_OPTIONS.forEach(function (opt) {
        var active = selectedStatus === opt.value;
        pillRow.appendChild(
          el('button', {
            type: 'button',
            role: 'radio',
            'aria-checked': active ? 'true' : 'false',
            'data-status': opt.value,
            className: 'checkin-pill' + (active ? ' is-active' : ''),
            text: opt.label,
            onClick: function () {
              selectedStatus = opt.value;
              renderCheckinPills();
            }
          })
        );
      });
    }
    renderCheckinPills();

    var nicknameInput = el('input', {
      type: 'text',
      className: 'field-input',
      placeholder: '你的昵称',
      maxlength: 24,
      value: preferredNickname,
      'aria-label': '你的昵称'
    });

    var seatNoteInput = el('input', {
      type: 'text',
      className: 'field-input',
      placeholder: '桌号或位置备注（选填，如：4楼A18靠窗）',
      maxlength: 40,
      value: (savedCheckin && savedCheckin.seat_note) || '',
      'aria-label': '桌号备注'
    });

    var updateBtn = el('button', {
      type: 'button',
      className: 'btn btn-primary',
      text: '更新状态'
    });

    var updating = false;
    updateBtn.addEventListener('click', function () {
      if (updating) {
        return;
      }
      var nickname = nicknameInput.value.trim();
      var seatNote = seatNoteInput.value.trim();
      if (!nickname) {
        setCheckinError('先填写你的昵称再更新状态');
        nicknameInput.focus();
        return;
      }
      setCheckinError('');
      updating = true;
      updateBtn.disabled = true;
      updateBtn.textContent = '更新中…';

      var payload = {
        nickname: nickname,
        status: selectedStatus,
        seat_note: seatNote || null
      };

      api.upsertCheckin(shareCode, payload).then(
        function (res) {
          updating = false;
          updateBtn.disabled = false;
          updateBtn.textContent = '更新状态';
          api.saveCheckin(shareCode, {
            nickname: nickname,
            status: selectedStatus,
            seat_note: seatNote
          });
          var updatedList = res && Array.isArray(res.checkins) ? res.checkins : [];
          renderCheckinBoardList(boardContainer, updatedList);
          api.showToast('状态已更新');
        },
        function (err) {
          updating = false;
          updateBtn.disabled = false;
          updateBtn.textContent = '更新状态';
          setCheckinError((err && err.message) || '更新失败，请稍后再试');
        }
      );
    });

    var checkinCard = el('section', { className: 'card card-enter' }, [
      el('h2', { className: 'card-title' }, [
        '到哪了',
        typeof onRefresh === 'function'
          ? el('button', {
            type: 'button',
            className: 'refresh-text-btn',
            text: '刷新动态',
            onClick: onRefresh
          })
          : null
      ]),
      pillRow,
      el('div', { className: 'checkin-field-stack' }, [
        nicknameInput,
        seatNoteInput,
        updateBtn
      ]),
      errorSlot,
      boardContainer
    ]);

    root.appendChild(checkinCard);
  }

  function initWeChatBanner() {
    var api = global.GPApi;
    var banner = global.document.getElementById('wechat-banner');
    var copyBtn = global.document.getElementById('btn-copy-link');
    if (copyBtn) {
      copyBtn.addEventListener('click', function () {
        api.copyText(global.location.href).then(function (ok) {
          api.showToast(ok ? '链接已复制，去浏览器粘贴打开' : '复制失败，请点右上角菜单打开');
        });
      });
    }
    if (banner && api.isWeChatBrowser()) {
      banner.hidden = false;
    }
  }

  function bootstrap() {
    initWeChatBanner();
    var root = global.document.getElementById('app-root');
    if (!root) {
      return;
    }
    var api = global.GPApi;
    var shareCode = api.getShareCodeFromPath();

    function loadSession() {
      if (!shareCode || !/^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{10}$/.test(shareCode)) {
        renderStateCard(root, {
          subtitle: '聚点',
          circleClass: 'is-danger',
          title: '链接不太完整',
          desc: '请回微信群重新点击团长发送的聚会链接'
        });
        return;
      }

      api.fetchPublicSession(shareCode).then(
        function (session) {
          if (session.status === 'CONFIRMED' || session.status === 'COMPLETED') {
            render(root, session, loadSession);
          } else if (global.GPForm && typeof global.GPForm.render === 'function') {
            global.GPForm.render(root, session, loadSession);
          } else {
            renderStateCard(root, {
              subtitle: '聚点',
              circleClass: 'is-danger',
              title: '页面没加载完整',
              desc: '请刷新页面重试',
              actionLabel: '重新加载',
              onAction: loadSession
            });
          }
        },
        function (err) {
          var status = err && err.status;
          if (status === 410) {
            renderStateCard(root, {
              subtitle: '已过期',
              circleClass: 'is-warn',
              title: '链接已过期',
              desc: '这场聚会的分享链接已超过 7 天有效期'
            });
          } else if (status === 404) {
            renderStateCard(root, {
              subtitle: '未找到',
              circleClass: 'is-danger',
              title: '没找到这场聚会',
              desc: '分享链接可能有误，请回微信群让团长重新发送'
            });
          } else {
            renderStateCard(root, {
              subtitle: '聚点',
              circleClass: 'is-warn',
              title: '暂时连不上服务器',
              desc: (err && err.message) || '请检查网络后重试',
              actionLabel: '重新加载',
              onAction: loadSession
            });
          }
        }
      );
    }

    loadSession();
  }

  global.GPResult = {
    render: render
  };

  if (global.document.readyState === 'loading') {
    global.document.addEventListener('DOMContentLoaded', bootstrap);
  } else {
    bootstrap();
  }
}(window));
