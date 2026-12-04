/*
Trang chat LocalGPT: giao diện streaming, khối hiển thị suy nghĩ,
dừng/thử lại và hiển thị lỗi trực tiếp. Sử dụng JavaScript thuần.
*/
(function () {
    'use strict';

    const MAX_HISTORY = 40; // Phải khớp với @Size(max = 40) trong ChatRequest.

    const ICON = {
        send: '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 19V5M5 12l7-7 7 7"/></svg>',
        stop: '<svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><rect x="4" y="4" width="16" height="16" rx="3"/></svg>',
        spark: '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M12 2l1.8 7.2L21 11l-7.2 1.8L12 20l-1.8-7.2L3 11l7.2-1.8z"/></svg>',
        copy: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15V6a2 2 0 0 1 2-2h9"/></svg>',
        retry: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>',
        success: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="m8 12 2.5 2.5L16 9"/></svg>',
        error: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M10.3 3.9 2.5 17.4A1.8 1.8 0 0 0 4 20h16a1.8 1.8 0 0 0 1.5-2.6L13.7 3.9a2 2 0 0 0-3.4 0Z"/><path d="M12 9v4m0 3h.01"/></svg>',
        info: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 11v5m0-8h.01"/></svg>',
        close: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m18 6-12 12M6 6l12 12"/></svg>'
    };

    // Phân loại theo mã lỗi, không dựa vào nội dung thông báo. Nếu không khớp thì dùng thông báo từ máy chủ.
    const ERRORS = {
        NETWORK: { title: 'Không kết nối được tới máy chủ LocalGPT.', hint: 'Kiểm tra ứng dụng còn đang chạy rồi thử lại.' },
        STREAM_INTERRUPTED: { title: 'Kết nối bị ngắt trước khi phản hồi hoàn tất.', hint: 'Thử lại hoặc chọn model nhỏ hơn.' },
        E001: { title: 'Yêu cầu không hợp lệ.' },
        E003: { title: 'Model này không nằm trong danh sách cho phép.', hint: 'Chọn model khác trong danh sách.' },
        E004: { title: 'Model chưa được tải trong Ollama.', hint: function (m) { return 'Chạy: ollama pull ' + m; } },
        E006: { title: 'Không kết nối được tới Ollama.', hint: 'Hãy chạy "ollama serve" rồi thử lại.' },
        E007: { title: 'Ollama phản hồi quá lâu.', hint: 'Lần gọi đầu tiên phải nạp model vào bộ nhớ. Hãy thử lại hoặc chọn model nhỏ hơn.' },
        E008: { title: 'Ollama trả về lỗi.', hint: 'Xem log của Ollama để biết chi tiết.' },
        E009: { title: 'Đã xảy ra lỗi không mong muốn.' }
    };

    const $ = function (id) { return document.getElementById(id); };
    const els = {
        shell: $('chat-shell'), conversation: $('conversation'), messages: $('messages'),
        form: $('composer'), input: $('prompt'), send: $('send-btn'),
        model: $('model-select'), modelButton: $('model-picker-btn'), modelLabel: $('model-picker-label'),
        modelMenu: $('model-picker-menu'), modelOptions: $('model-options'),
        think: $('think-toggle'),
        greeting: $('greeting-text'), toastRegion: $('toast-region'),
        sidebarToggle: $('sidebar-toggle'),
        profilePopover: $('profile-popover'), profileTrigger: $('profile-trigger'),
        profileEdit: $('profile-edit-btn'),
        profileSave: $('profile-save-btn'), profileNickname: $('profile-nickname'),
        profileFullName: $('profile-full-name'), profileFile: $('profile-avatar-file'),
        profileFileName: $('profile-file-name'), profileDisplayName: $('profile-display-name'),
        profileAvatar: $('profile-avatar'), profileAvatarPlaceholder: $('profile-avatar-placeholder'),
        profilePreview: $('profile-preview'), profilePreviewPlaceholder: $('profile-preview-placeholder'),
        profileViewAvatar: $('profile-view-avatar'), profileImageDialog: $('profile-image-dialog'),
        profileImageLarge: $('profile-image-large'), profileImageClose: $('profile-image-close')
    };
    const state = {
        config: null, configLoading: false, history: [], streaming: false, controller: null, stick: true, lastModel: '',
        profile: { nickname: '', fullName: '', avatar: null }, profileAvatar: null, profileSaving: false
    };
    const toastTimers = new WeakMap();
    const MAX_AVATAR_BYTES = 1024 * 1024;
    let configController = null;

    /* ---------- Markdown (bản rút gọn, ưu tiên escape để an toàn; có thể thay bằng marked + DOMPurify nếu cần bảng...) ---------- */
    function escapeHtml(s) {
        return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
    }
    function fmt(h) {
        return h
            .replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>')
            .replace(/(^|[^*])\*([^*\n]+)\*/g, '$1<em>$2</em>')
            .replace(/\[([^\]\n]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>');
    }
    function inline(s) {
        return s.split(/(`[^`\n]+`)/g).map(function (part, i) {
            return i % 2 ? '<code>' + escapeHtml(part.slice(1, -1)) + '</code>' : fmt(escapeHtml(part));
        }).join('');
    }
    function codeBlock(code, lang) {
        return '<div class="code-block"><div class="code-head"><span>' + escapeHtml(lang || 'code') +
            '</span><button type="button" class="code-copy">Sao chép</button></div><pre><code>' +
            escapeHtml(code) + '</code></pre></div>';
    }
    function renderMarkdown(src) {
        const lines = src.replace(/\r\n/g, '\n').split('\n');
        const out = [];
        let para = [];
        let list = null;
        const flushPara = function () {
            if (para.length) { out.push('<p>' + inline(para.join('\n')).replace(/\n/g, '<br>') + '</p>'); para = []; }
        };
        const flushList = function () {
            if (list) {
                out.push('<' + list.tag + '>' + list.items.map(function (x) { return '<li>' + inline(x) + '</li>'; }).join('') + '</' + list.tag + '>');
                list = null;
            }
        };
        let i = 0;
        while (i < lines.length) {
            const line = lines[i];
            const fence = line.match(/^```\s*([\w+#-]*)\s*$/);
            if (fence) {
                flushPara(); flushList();
                const code = [];
                i++;
                while (i < lines.length && !/^```\s*$/.test(lines[i])) { code.push(lines[i]); i++; }
                i++; // Bỏ qua dấu đóng khối mã hoặc kết thúc văn bản khi luồng chưa hoàn tất.
                out.push(codeBlock(code.join('\n'), fence[1]));
                continue;
            }
            const heading = line.match(/^(#{1,6})\s+(.*)$/);
            const ul = line.match(/^\s*[-*+]\s+(.*)$/);
            const ol = line.match(/^\s*\d+[.)]\s+(.*)$/);
            if (heading) {
                flushPara(); flushList();
                out.push('<h' + heading[1].length + '>' + inline(heading[2]) + '</h' + heading[1].length + '>');
            } else if (ul || ol) {
                flushPara();
                const tag = ul ? 'ul' : 'ol';
                if (list && list.tag !== tag) flushList();
                if (!list) list = { tag: tag, items: [] };
                list.items.push((ul || ol)[1]);
            } else if (line.trim() === '') {
                flushPara(); flushList();
            } else {
                flushList();
                para.push(line);
            }
            i++;
        }
        flushPara(); flushList();
        return out.join('');
    }

    /* ---------- Hàm tiện ích ---------- */
    async function copyText(text) {
        try { await navigator.clipboard.writeText(text); return true; } catch (_) { /* Dùng phương án dự phòng bên dưới. */ }
        const ta = document.createElement('textarea');
        ta.value = text; ta.style.position = 'fixed'; ta.style.opacity = '0';
        document.body.appendChild(ta); ta.select();
        let ok = false;
        try { ok = document.execCommand('copy'); } catch (_) { /* Bỏ qua nếu trình duyệt không hỗ trợ. */ }
        ta.remove();
        return ok;
    }
    function dismissToast(toast) {
        const timer = toastTimers.get(toast);
        if (timer) clearTimeout(timer);
        toastTimers.delete(toast);
        toast.classList.add('is-leaving');
        setTimeout(function () { toast.remove(); }, 180);
    }
    function showToast(type, title, message, action) {
        const toast = document.createElement('div');
        toast.className = 'app-toast app-toast-' + type;
        toast.setAttribute('role', type === 'error' ? 'alert' : 'status');

        const icon = document.createElement('span');
        icon.className = 'toast-icon';
        icon.setAttribute('aria-hidden', 'true');
        icon.innerHTML = ICON[type] || ICON.info;

        const content = document.createElement('div');
        content.className = 'toast-content';
        const heading = document.createElement('div');
        heading.className = 'toast-title';
        heading.textContent = title;
        content.appendChild(heading);
        if (message) {
            const detail = document.createElement('div');
            detail.className = 'toast-message';
            detail.textContent = message;
            content.appendChild(detail);
        }

        if (action) {
            const actionButton = document.createElement('button');
            actionButton.type = 'button';
            actionButton.className = 'toast-action';
            actionButton.textContent = action.label;
            actionButton.addEventListener('click', function () {
                dismissToast(toast);
                action.run();
            });
            content.appendChild(actionButton);
        }

        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'toast-close';
        close.setAttribute('aria-label', 'Đóng thông báo');
        close.innerHTML = ICON.close;
        close.addEventListener('click', function () { dismissToast(toast); });

        toast.append(icon, content, close);
        els.toastRegion.appendChild(toast);
        toastTimers.set(toast, setTimeout(function () { dismissToast(toast); }, action ? 12000 : 5000));
        return toast;
    }
    function scrollToBottom(force) {
        if (force || state.stick) els.conversation.scrollTop = els.conversation.scrollHeight;
    }
    function autoGrow() {
        els.input.style.height = 'auto';
        els.input.style.height = Math.min(els.input.scrollHeight, 200) + 'px';
    }
    function setEmpty(empty) { els.shell.classList.toggle('is-empty', empty); }

    function renderProfile(profile) {
        state.profile = profile;
        state.profileAvatar = profile.avatar;
        els.profileNickname.value = profile.nickname || '';
        els.profileFullName.value = profile.fullName || '';
        els.profileDisplayName.textContent = profile.nickname || profile.fullName || 'Thiết lập hồ sơ';
        [els.profileAvatar, els.profilePreview].forEach(function (image) {
            if (profile.avatar) {
                image.src = profile.avatar;
                image.hidden = false;
            } else {
                image.removeAttribute('src');
                image.hidden = true;
            }
        });
        els.profileAvatarPlaceholder.hidden = Boolean(profile.avatar);
        els.profilePreviewPlaceholder.hidden = Boolean(profile.avatar);
        els.profileFileName.textContent = profile.avatar ? 'Đã có ảnh đại diện' : 'PNG, JPEG hoặc GIF · tối đa 1 MB';
        els.profileViewAvatar.hidden = !profile.avatar;
        if (profile.avatar) els.profileImageLarge.src = profile.avatar;
        else els.profileImageLarge.removeAttribute('src');
        greet();
    }

    function setProfileEditing(editing) {
        els.profilePopover.classList.toggle('is-editing', editing);
        els.profileNickname.readOnly = !editing;
        els.profileFullName.readOnly = !editing;
        els.profileFile.disabled = !editing;
        els.profileEdit.hidden = editing;
        els.profileSave.hidden = !editing;
        els.profileSave.disabled = state.profileSaving;
    }

    function closeProfilePopover() {
        els.profilePopover.hidden = true;
        els.profileTrigger.setAttribute('aria-expanded', 'false');
    }

    function openProfilePopover() {
        els.profilePopover.hidden = false;
        els.profileTrigger.setAttribute('aria-expanded', 'true');
    }

    async function loadProfile() {
        try {
            renderProfile(await Api.getJson('/api/profile'));
        } catch (e) {
            const err = e instanceof Api.ApiError ? e : new Api.ApiError({ code: 'E009' });
            showToast('error', 'Không tải được hồ sơ', err.message);
        }
    }

    async function saveProfile() {
        if (state.profileSaving) return;
        state.profileSaving = true;
        els.profileSave.disabled = true;
        try {
            const profile = await Api.putJson('/api/profile', {
                nickname: els.profileNickname.value.trim(),
                fullName: els.profileFullName.value.trim(),
                avatar: state.profileAvatar
            });
            renderProfile(profile);
            setProfileEditing(false);
            showToast('success', 'Đã lưu hồ sơ', '');
        } catch (e) {
            const err = e instanceof Api.ApiError ? e : new Api.ApiError({ code: 'E009' });
            showToast('error', 'Không lưu được hồ sơ', err.message);
        } finally {
            state.profileSaving = false;
            els.profileSave.disabled = false;
        }
    }

    function chooseProfileAvatar(file) {
        if (!file) return;
        if (!['image/png', 'image/jpeg', 'image/gif'].includes(file.type) || file.size > MAX_AVATAR_BYTES) {
            els.profileFile.value = '';
            showToast('error', 'Ảnh không hợp lệ', 'Chọn ảnh PNG, JPEG hoặc GIF có dung lượng tối đa 1 MB.');
            return;
        }
        const reader = new FileReader();
        reader.addEventListener('load', function () {
            if (typeof reader.result !== 'string') {
                showToast('error', 'Không đọc được ảnh', 'Hãy chọn lại tệp ảnh.');
                return;
            }
            state.profileAvatar = reader.result;
            els.profilePreview.src = reader.result;
            els.profilePreview.hidden = false;
            els.profilePreviewPlaceholder.hidden = true;
            els.profileFileName.textContent = file.name;
            els.profileViewAvatar.hidden = false;
            els.profileImageLarge.src = reader.result;
        });
        reader.addEventListener('error', function () {
            showToast('error', 'Không đọc được ảnh', 'Hãy chọn lại tệp ảnh.');
        });
        reader.readAsDataURL(file);
    }

    function updateSendButton() {
        if (state.streaming) {
            els.send.innerHTML = ICON.stop; els.send.disabled = false;
            els.send.title = 'Dừng'; els.send.setAttribute('aria-label', 'Dừng');
        } else {
            els.send.innerHTML = ICON.send;
            els.send.disabled = state.configLoading || !state.config || !els.input.value.trim();
            els.send.title = 'Gửi'; els.send.setAttribute('aria-label', 'Gửi');
        }
    }
    function setStreaming(on) {
        state.streaming = on;
        els.model.disabled = on || state.configLoading || !state.config;
        els.modelButton.disabled = on || state.configLoading || !state.config;
        els.think.disabled = on || state.configLoading || !state.config;
        if (on) closeModelMenu();
        updateSendButton();
    }

    function closeModelMenu() {
        els.modelMenu.hidden = true;
        els.modelButton.setAttribute('aria-expanded', 'false');
    }

    function renderModelOptions() {
        els.modelOptions.replaceChildren();
        Array.from(els.model.options).forEach(function (option) {
            const button = document.createElement('button');
            button.type = 'button';
            button.className = 'model-option';
            button.textContent = option.textContent;
            button.dataset.model = option.value;
            button.setAttribute('role', 'radio');
            button.setAttribute('aria-checked', String(option.value === els.model.value));
            button.addEventListener('click', function () {
                els.model.value = option.value;
                els.modelLabel.textContent = option.textContent;
                els.modelOptions.querySelectorAll('.model-option').forEach(function (item) {
                    item.setAttribute('aria-checked', String(item === button));
                });
                closeModelMenu();
                els.modelButton.focus();
            });
            els.modelOptions.appendChild(button);
        });
    }

    /* ---------- Thông báo nhanh ---------- */
    function showError(err, onRetry) {
        const info = ERRORS[err.code] || {};
        const details = [];
        const hint = typeof info.hint === 'function' ? info.hint(state.lastModel) : info.hint;
        if (hint) details.push(hint);
        if (err.errors && err.errors.length) {
            err.errors.forEach(function (fieldError) {
                details.push(fieldError.field + ': ' + fieldError.reason);
            });
        }
        details.push('Mã lỗi: ' + err.code);
        return showToast('error', info.title || err.message, details.join('\n'), onRetry
            ? { label: 'Thử lại', run: onRetry }
            : null);
    }
    function clearErrors() {
        els.toastRegion.querySelectorAll('.app-toast-error').forEach(dismissToast);
    }

    /* ---------- Các nút tin nhắn ---------- */
    function addUserMessage(text) {
        const row = document.createElement('div');
        row.className = 'msg msg-user';
        const bubble = document.createElement('div');
        bubble.className = 'bubble';
        bubble.textContent = text;
        row.appendChild(bubble);
        els.messages.appendChild(row);
        return row;
    }
    function createAssistant() {
        const root = document.createElement('div');
        root.className = 'msg msg-assistant streaming';
        const body = document.createElement('div');
        body.className = 'msg-body';
        const footer = document.createElement('div');
        footer.className = 'msg-footer';
        footer.innerHTML = '<span class="spark">' + ICON.spark + '</span>';
        root.append(body, footer);
        els.messages.appendChild(root);
        return { root: root, body: body, footer: footer, thinking: null };
    }
    function iconButton(svg, label, handler, extraClass) {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'icon-btn' + (extraClass ? ' ' + extraClass : '');
        b.title = label;
        b.setAttribute('aria-label', label);
        b.innerHTML = svg;
        b.addEventListener('click', function () { handler(b); });
        return b;
    }
    function addFooter(a, opts) {
        const bar = document.createElement('div');
        bar.className = 'msg-actions';
        if (opts.text) {
            bar.append(iconButton(ICON.copy, 'Sao chép', async function (b) {
                if (await copyText(opts.text)) {
                    b.classList.add('ok');
                    showToast('success', 'Đã sao chép', 'Nội dung đã được sao chép vào bộ nhớ tạm.');
                    setTimeout(function () { b.classList.remove('ok'); }, 1200);
                } else {
                    showToast('error', 'Không thể sao chép', 'Trình duyệt không cho phép truy cập bộ nhớ tạm.');
                }
            }));
        }
        if (opts.onRetry) bar.append(iconButton(ICON.retry, 'Thử lại', opts.onRetry, 'retry-btn'));
        a.footer.append(bar);
        if (opts.note) {
            const n = document.createElement('span');
            n.className = 'msg-meta';
            n.textContent = opts.note;
            a.footer.append(n);
        }
    }
    function metricsNote(m, model, think) {
        const parts = [];
        if (m.completionTokens != null) parts.push(m.completionTokens + ' token');
        if (m.tokensPerSecond != null) parts.push(m.tokensPerSecond.toFixed(1) + ' token/s');
        if (m.totalDurationMs != null) parts.push((m.totalDurationMs / 1000).toFixed(1) + ' giây');
        parts.push(model + (think ? ' · think' : ''));
        return parts.join(' · ');
    }

    /* ---------- Khối suy nghĩ ---------- */
    const thinkSecs = function (turn) { return Math.max(1, Math.round((Date.now() - turn.thinkStart) / 1000)); };
    function ensureThinking(a, turn) {
        if (a.thinking) return;
        const details = document.createElement('details');
        details.className = 'thinking';
        details.open = true;
        const summary = document.createElement('summary');
        summary.textContent = 'Đang suy nghĩ…';
        const content = document.createElement('div');
        content.className = 'thinking-body';
        details.append(summary, content);
        a.root.insertBefore(details, a.body);
        a.thinking = { details: details, summary: summary, content: content };
        turn.thinkStart = Date.now();
        turn.thinkTimer = setInterval(function () {
            summary.textContent = 'Đang suy nghĩ… ' + thinkSecs(turn) + ' giây';
        }, 1000);
    }
    function endThinking(a, turn) {
        if (!a.thinking || turn.thinkTimer === null) return;
        clearInterval(turn.thinkTimer);
        turn.thinkTimer = null;
        a.thinking.summary.textContent = 'Đã suy nghĩ ' + thinkSecs(turn) + ' giây';
        a.thinking.details.open = false;
    }
    function scheduleRender(a, turn) {
        if (turn.raf) return;
        turn.raf = requestAnimationFrame(function () {
            turn.raf = 0;
            a.body.innerHTML = renderMarkdown(turn.text);
            scrollToBottom();
        });
    }

    /* ---------- Một lượt trò chuyện ---------- */
    async function runTurn(text, userEl) {
        clearErrors();
        els.messages.querySelectorAll('.retry-btn').forEach(function (b) { b.remove(); });
        setEmpty(false);

        const a = createAssistant();
        const model = els.model.value;
        const think = els.think.checked;
        state.lastModel = model;
        const turn = { text: '', thinkStart: 0, thinkTimer: null, raf: 0, metrics: null, done: false };
        const ctrl = new AbortController();
        state.controller = ctrl;
        setStreaming(true);
        scrollToBottom(true);

        let error = null;
        let aborted = false;
        try {
            const res = await Api.openStream('/api/chat/stream',
                { message: text, model: model, think: think, history: state.history.slice(-MAX_HISTORY) }, ctrl.signal);

            for await (const evt of Api.readSse(res)) {
                let data;
                try { data = JSON.parse(evt.data); } catch (_) { continue; }
                switch (evt.event) {
                    case 'thinking':
                        ensureThinking(a, turn);
                        a.thinking.content.textContent += data.text;
                        a.thinking.content.scrollTop = a.thinking.content.scrollHeight;
                        break;
                    case 'token':
                        endThinking(a, turn);
                        turn.text += data.text;
                        scheduleRender(a, turn);
                        break;
                    case 'done':
                        turn.metrics = data.data || {};
                        turn.done = true;
                        break;
                    case 'error':
                        throw new Api.ApiError(data);
                    default: // Sự kiện 'meta'.
                        break;
                }
            }
            if (!turn.done) throw new Api.ApiError({ code: 'STREAM_INTERRUPTED', message: 'Luồng phản hồi bị gián đoạn' });
        } catch (e) {
            if (e && e.name === 'AbortError') aborted = true;
            else error = e instanceof Api.ApiError ? e : new Api.ApiError({ code: 'E009', message: 'Đã xảy ra lỗi không mong muốn' });
        }

        // Hoàn tất lượt trò chuyện.
        if (turn.raf) { cancelAnimationFrame(turn.raf); turn.raf = 0; }
        endThinking(a, turn);
        a.body.innerHTML = renderMarkdown(turn.text);
        a.root.classList.remove('streaming');
        state.controller = null;

        let pushed = false;
        if (!error && turn.text) {
            state.history.push({ role: 'user', content: text }, { role: 'assistant', content: turn.text });
            state.history = state.history.slice(-MAX_HISTORY);
            pushed = true;
        }
        const retry = function () {
            a.root.remove();
            if (pushed) state.history.splice(-2, 2);
            runTurn(text, userEl);
        };

        if (error) {
            showError(error, function () { a.root.remove(); runTurn(text, userEl); });
            if (!turn.text && !a.thinking) a.root.querySelector('.msg-footer').remove();
        } else if (aborted) {
            addFooter(a, { text: turn.text, onRetry: retry, note: 'Đã dừng' });
            showToast('info', 'Đã dừng phản hồi', 'Bạn có thể tiếp tục bằng cách gửi tin nhắn mới.');
        } else {
            addFooter(a, { text: turn.text, onRetry: retry, note: metricsNote(turn.metrics, model, think) });
        }

        setStreaming(false);
        scrollToBottom();
        if (!state.streaming) els.input.focus();
    }

    /* ---------- Gắn sự kiện giao diện ---------- */
    function submit() {
        if (state.streaming || state.configLoading || !state.config) return;
        const text = els.input.value.trim();
        if (!text) return;
        els.input.value = '';
        autoGrow();
        updateSendButton();
        state.stick = true;
        setEmpty(false);
        runTurn(text, addUserMessage(text));
    }

    async function loadConfig() {
        if (configController) configController.abort();
        const controller = new AbortController();
        configController = controller;
        const selectedModel = state.config ? els.model.value : '';
        const selectedThink = state.config ? els.think.checked : null;
        state.configLoading = true;
        els.modelButton.classList.add('is-loading');
        els.modelButton.setAttribute('aria-busy', 'true');
        setStreaming(state.streaming);
        clearErrors();
        try {
            const cfg = await Api.getJson('/api/chat/models', { signal: controller.signal, cache: 'no-store' });
            if (configController !== controller || controller.signal.aborted) return;
            const models = Array.isArray(cfg.models)
                ? Array.from(new Set(cfg.models.filter(function (model) {
                    return typeof model === 'string' && model.trim();
                })))
                : [];
            const defaultModel = typeof cfg.defaultModel === 'string' ? cfg.defaultModel.trim() : '';
            if (defaultModel && !models.includes(defaultModel)) {
                models.unshift(defaultModel);
            }
            if (!models.length) throw new Error('Ollama không có model nào và chưa cấu hình model mặc định');

            els.model.replaceChildren();
            models.forEach(function (m) {
                const opt = document.createElement('option');
                opt.value = m; opt.textContent = m;
                els.model.appendChild(opt);
            });
            els.model.value = models.includes(selectedModel) ? selectedModel : defaultModel || models[0];
            els.modelLabel.textContent = els.model.value;
            renderModelOptions();
            els.think.checked = selectedThink === null ? cfg.thinkDefault : selectedThink;
            state.config = cfg;
        } catch (e) {
            if (configController !== controller || controller.signal.aborted) return;
            const err = e instanceof Api.ApiError ? e : new Api.ApiError({ code: 'E009' });
            showError(err, loadConfig);
        } finally {
            if (configController === controller) {
                configController = null;
                state.configLoading = false;
                els.modelButton.classList.remove('is-loading');
                els.modelButton.setAttribute('aria-busy', 'false');
                setStreaming(state.streaming);
            }
        }
    }

    function greet() {
        const phrases = [
            [['Chủ nhật thư thái', '!'], ['Chủ nhật của bạn thế nào rồi', '?']],
            [['Thứ hai khởi đầu thật nhẹ nhàng', '!'], ['Tuần mới của bạn thế nào rồi', '?']],
            [['Thứ ba tốt lành', '!'], ['Thứ ba của bạn đang ổn chứ', '?']],
            [['Thứ tư nhiều năng lượng nhé', '!'], ['Thứ tư của bạn thế nào rồi', '?']],
            [['Thứ năm tốt lành', '!'], ['Thứ năm của bạn đang thế nào', '?']],
            [['Thứ sáu tốt lành', '!'], ['Thứ sáu của bạn thế nào rồi', '?']],
            [['Thứ bảy thật vui nhé', '!'], ['Cuối tuần của bạn bắt đầu thế nào', '?']]
        ];
        const today = phrases[new Date().getDay()];
        const phrase = today[Math.floor(Math.random() * today.length)];
        const nickname = state.profile.nickname.trim();
        els.greeting.textContent = phrase[0] + (nickname ? ', ' + nickname : '') + phrase[1];
    }

    els.form.addEventListener('submit', function (e) {
        e.preventDefault();
        if (state.streaming) { if (state.controller) state.controller.abort(); return; }
        submit();
    });
    els.input.addEventListener('keydown', function (e) {
        // isComposing / 229: không gửi khi bộ gõ tiếng Việt (Telex/VNI) đang tạo dấu.
        if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && e.keyCode !== 229) {
            e.preventDefault();
            submit();
        }
    });
    els.input.addEventListener('input', function () { autoGrow(); updateSendButton(); });
    els.profileTrigger.addEventListener('click', openProfilePopover);
    els.profileEdit.addEventListener('click', function () { setProfileEditing(true); els.profileNickname.focus(); });
    els.profileSave.addEventListener('click', saveProfile);
    els.profileFile.addEventListener('change', function () { chooseProfileAvatar(els.profileFile.files[0]); });
    els.profileViewAvatar.addEventListener('click', function () {
        if (state.profileAvatar) els.profileImageDialog.showModal();
    });
    els.profileImageClose.addEventListener('click', function () { els.profileImageDialog.close(); });
    els.profileImageDialog.addEventListener('click', function (e) {
        if (e.target === els.profileImageDialog) els.profileImageDialog.close();
    });
    els.modelButton.addEventListener('click', function () {
        const open = els.modelMenu.hidden;
        els.modelMenu.hidden = !open;
        els.modelButton.setAttribute('aria-expanded', String(open));
    });
    document.addEventListener('pointerdown', function (e) {
        if (!e.target.closest('.model-picker')) closeModelMenu();
        if (!e.target.closest('.sidebar-profile')) closeProfilePopover();
    });
    document.addEventListener('keydown', function (e) {
        if (e.key === 'Escape' && !els.modelMenu.hidden) {
            closeModelMenu();
            els.modelButton.focus();
        }
        if (e.key === 'Escape' && !els.profilePopover.hidden) {
            closeProfilePopover();
            els.profileTrigger.focus();
        }
    });
    els.conversation.addEventListener('scroll', function () {
        const c = els.conversation;
        state.stick = c.scrollHeight - c.scrollTop - c.clientHeight < 80;
    });
    els.messages.addEventListener('click', async function (e) {
        const btn = e.target.closest('.code-copy');
        if (!btn) return;
        const code = btn.closest('.code-block').querySelector('code').textContent;
        if (await copyText(code)) {
            btn.textContent = 'Đã sao chép';
            showToast('success', 'Đã sao chép', 'Mã nguồn đã được sao chép vào bộ nhớ tạm.');
            setTimeout(function () { btn.textContent = 'Sao chép'; }, 1200);
        } else {
            showToast('error', 'Không thể sao chép', 'Trình duyệt không cho phép truy cập bộ nhớ tạm.');
        }
    });

    if (window.matchMedia('(max-width: 520px)').matches) {
        document.body.classList.add('sidebar-collapsed');
        els.sidebarToggle.setAttribute('aria-expanded', 'false');
        els.sidebarToggle.setAttribute('aria-label', 'Mở rộng thanh bên');
    }
    els.sidebarToggle.addEventListener('click', function () {
        const collapsed = document.body.classList.toggle('sidebar-collapsed');
        els.sidebarToggle.setAttribute('aria-expanded', String(!collapsed));
        els.sidebarToggle.setAttribute('aria-label', collapsed ? 'Mở rộng thanh bên' : 'Thu gọn thanh bên');
    });

    greet();
    updateSendButton();
    setStreaming(false);
    function initializeChat() {
        if (!state.streaming) {
            loadProfile();
            loadConfig();
        }
        els.input.focus();
    }
    window.addEventListener('eduhub:view-change', function (event) {
        if (event.detail.view === 'chat') {
            initializeChat();
        } else if (configController) {
            configController.abort();
            configController = null;
            state.configLoading = false;
            els.modelButton.classList.remove('is-loading');
            els.modelButton.setAttribute('aria-busy', 'false');
            setStreaming(state.streaming);
        }
    });
})();
