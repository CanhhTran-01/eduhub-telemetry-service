(function () {
    'use strict';

    const root = document.getElementById('events-dashboard');
    if (!root) return;

    const endpoint = '/api/telemetry/events';
    const pageSize = 50;
    const $ = function (id) { return document.getElementById(id); };
    const els = {
        alert: $('events-alert'),
        connection: root.querySelector('.events-connection'),
        source: $('events-source'),
        search: $('events-search'),
        rows: $('events-rows'),
        empty: $('events-empty'),
        pageInfo: $('events-page-info'),
        prev: $('events-prev'),
        next: $('events-next'),
        detail: $('events-detail'),
        detailTitle: $('events-detail-title'),
        detailStatus: $('events-detail-status'),
        detailId: $('events-detail-id'),
        detailSource: $('events-detail-source'),
        detailOccurred: $('events-detail-occurred'),
        detailReceived: $('events-detail-received'),
        detailTrace: $('events-detail-trace'),
        detailRetry: $('events-detail-retry'),
        detailProcessed: $('events-detail-processed'),
        detailError: $('events-detail-error'),
        detailPayload: $('events-detail-payload'),
        retry: $('events-retry')
    };
    let statusFilter = '';
    let query = '';
    let pageNumber = 0;
    let totalPages = 0;
    let events = [];
    let selectedId = null;
    let selectedDetail = null;
    let eventSource = null;
    let connectedBefore = false;
    let requestSequence = 0;
    let searchTimer = null;

    function showError(message) {
        els.alert.textContent = message;
        els.alert.hidden = !message;
    }

    function formatDate(value) {
        if (!value) return '—';
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return '—';
        return new Intl.DateTimeFormat('vi-VN', {
            year: 'numeric', month: '2-digit', day: '2-digit',
            hour: '2-digit', minute: '2-digit', second: '2-digit'
        }).format(date);
    }

    function statusClass(status) {
        return 'events-status-' + String(status || '').toLowerCase();
    }

    function setConnection(text, connected) {
        els.connection.lastChild.textContent = text;
        els.connection.classList.toggle('is-connected', connected);
        els.connection.classList.toggle('is-disconnected', !connected);
    }

    function params() {
        const searchParams = new URLSearchParams({ page: String(pageNumber), size: String(pageSize) });
        if (statusFilter) searchParams.set('status', statusFilter);
        if (els.source.value) searchParams.set('source', els.source.value);
        if (query) searchParams.set('q', query);
        return searchParams;
    }

    async function loadList() {
        const sequence = ++requestSequence;
        try {
            const result = await Api.getJson(endpoint + '?' + params().toString(), { cache: 'no-store' });
            if (sequence !== requestSequence) return;
            events = result.items || [];
            totalPages = result.totalPages || 0;
            renderRows();
            renderPagination(result.totalElements || 0);
            showError('');
        } catch (error) {
            if (sequence === requestSequence) showError('Không thể tải danh sách sự kiện: ' + error.message);
        }
    }

    async function loadStats() {
        try {
            const stats = await Api.getJson(endpoint + '/stats', { cache: 'no-store' });
            $('events-stat-total').textContent = numberFormat(stats.total);
            $('events-stat-processed').textContent = numberFormat(stats.processed);
            $('events-stat-pending').textContent = numberFormat(stats.pending);
            $('events-stat-failed').textContent = numberFormat(stats.failed + stats.skipped);
        } catch (error) {
            showError('Không thể tải thống kê sự kiện: ' + error.message);
        }
    }

    async function loadSources() {
        try {
            const sources = await Api.getJson(endpoint + '/sources', { cache: 'no-store' });
            const current = els.source.value;
            els.source.replaceChildren(new Option('Mọi nguồn', ''));
            (sources || []).forEach(function (source) {
                els.source.add(new Option(source, source));
            });
            if ((sources || []).includes(current)) els.source.value = current;
        } catch (error) {
            showError('Không thể tải danh sách nguồn: ' + error.message);
        }
    }

    function numberFormat(value) {
        return new Intl.NumberFormat('vi-VN').format(Number(value) || 0);
    }

    function renderRows() {
        els.rows.replaceChildren();
        events.forEach(function (event) {
            const row = document.createElement('tr');
            row.tabIndex = 0;
            row.dataset.eventId = event.eventId;
            row.setAttribute('aria-selected', String(event.eventId === selectedId));
            if (event.eventId === selectedId) row.classList.add('is-selected');

            addCell(row, formatDate(event.occurredAt));
            addCell(row, event.source || '—');
            addCell(row, event.eventType + ':' + event.schemaVersion, 'events-mono');
            const statusCell = document.createElement('td');
            const badge = document.createElement('span');
            badge.className = 'events-status-badge ' + statusClass(event.processStatus);
            badge.textContent = event.processStatusLabel || event.processStatus;
            statusCell.appendChild(badge);
            row.appendChild(statusCell);
            addCell(row, String(event.retryCount));
            addCell(row, event.traceId ? event.traceId.slice(0, 8) : '—', 'events-mono');
            els.rows.appendChild(row);
        });
        els.empty.hidden = events.length > 0;
    }

    function addCell(row, value, className) {
        const cell = document.createElement('td');
        cell.textContent = value == null ? '—' : value;
        if (className) cell.className = className;
        row.appendChild(cell);
    }

    function renderPagination(totalElements) {
        if (totalElements === 0) {
            els.pageInfo.textContent = '0 sự kiện';
        } else {
            const first = pageNumber * pageSize + 1;
            const last = first + events.length - 1;
            els.pageInfo.textContent = first + '–' + last + ' / ' + numberFormat(totalElements);
        }
        els.prev.disabled = pageNumber <= 0;
        els.next.disabled = totalPages === 0 || pageNumber >= totalPages - 1;
    }

    async function loadDetail(eventId) {
        selectedId = eventId;
        selectedDetail = null;
        renderRows();
        els.detail.hidden = false;
        els.detail.setAttribute('aria-hidden', 'false');
        els.detailTitle.textContent = 'Đang tải chi tiết…';
        try {
            const response = await Api.getJson(endpoint + '/' + encodeURIComponent(eventId), { cache: 'no-store' });
            if (selectedId !== eventId) return;
            selectedDetail = response;
            renderDetail();
        } catch (error) {
            if (selectedId === eventId) {
                els.detailTitle.textContent = 'Không thể tải chi tiết';
                showError('Không thể tải chi tiết sự kiện: ' + error.message);
            }
        }
    }

    function renderDetail() {
        if (!selectedDetail) return;
        const event = selectedDetail.event;
        els.detailTitle.textContent = event.eventType + ':' + event.schemaVersion;
        els.detailStatus.textContent = event.processStatusLabel || event.processStatus;
        els.detailStatus.className = 'events-status-badge ' + statusClass(event.processStatus);
        els.detailStatus.hidden = false;
        els.detailId.textContent = event.eventId;
        els.detailSource.textContent = event.source || '—';
        els.detailOccurred.textContent = formatDate(event.occurredAt);
        els.detailReceived.textContent = formatDate(event.receivedAt);
        els.detailTrace.textContent = event.traceId || '—';
        els.detailRetry.textContent = String(event.retryCount);
        els.detailProcessed.textContent = formatDate(event.processedAt);
        els.detailError.textContent = event.processError || '';
        els.detailError.hidden = !event.processError;
        try {
            els.detailPayload.textContent = JSON.stringify(JSON.parse(selectedDetail.payload), null, 2);
        } catch (_) {
            els.detailPayload.textContent = selectedDetail.payload || '';
        }
        els.retry.hidden = event.processStatus !== 'FAILED';
        els.retry.disabled = false;
    }

    function closeDetail() {
        selectedId = null;
        selectedDetail = null;
        els.detail.hidden = true;
        els.detail.setAttribute('aria-hidden', 'true');
        renderRows();
    }

    function matchesFilters(event) {
        if (statusFilter && event.processStatus !== statusFilter) return false;
        if (els.source.value && String(event.source || '').toLowerCase() !== els.source.value.toLowerCase()) return false;
        const search = query.toLowerCase();
        return !search || [event.eventId, event.eventType, event.traceId]
            .some(function (value) { return value && value.toLowerCase().includes(search); });
    }

    function applyUpdate(event) {
        const index = events.findIndex(function (item) { return item.eventId === event.eventId; });
        if (index >= 0) {
            if (matchesFilters(event)) events[index] = event;
            else events.splice(index, 1);
        } else if (pageNumber === 0 && matchesFilters(event)) {
            events.unshift(event);
        }
        events.sort(function (a, b) { return new Date(b.occurredAt) - new Date(a.occurredAt); });
        events = events.slice(0, pageSize);
        renderRows();

        if (selectedId === event.eventId && selectedDetail) {
            selectedDetail.event = event;
            renderDetail();
        }
        loadStats();
    }

    function connect() {
        if (eventSource) eventSource.close();
        eventSource = new EventSource(endpoint + '/stream');
        eventSource.onopen = function () {
            setConnection('Đang cập nhật', true);
            if (connectedBefore) {
                loadList();
                loadStats();
            }
            connectedBefore = true;
        };
        eventSource.addEventListener('raw-event', function (message) {
            try {
                applyUpdate(JSON.parse(message.data));
            } catch (_) {
                showError('Không đọc được bản tin cập nhật sự kiện từ máy chủ.');
            }
        });
        eventSource.onerror = function () {
            setConnection('Đang kết nối lại', false);
        };
    }

    function activate() {
        connectedBefore = false;
        pageNumber = 0;
        Promise.all([loadList(), loadStats(), loadSources()]).finally(connect);
    }

    function deactivate() {
        if (eventSource) {
            eventSource.close();
            eventSource = null;
        }
        setConnection('Chưa kết nối', false);
    }

    root.querySelectorAll('[data-status]').forEach(function (button) {
        button.addEventListener('click', function () {
            statusFilter = button.dataset.status;
            pageNumber = 0;
            root.querySelectorAll('[data-status]').forEach(function (chip) {
                const active = chip === button;
                chip.classList.toggle('is-active', active);
                chip.setAttribute('aria-pressed', String(active));
            });
            loadList();
        });
    });
    els.source.addEventListener('change', function () {
        pageNumber = 0;
        loadList();
    });
    els.search.addEventListener('input', function () {
        window.clearTimeout(searchTimer);
        searchTimer = window.setTimeout(function () {
            query = els.search.value.trim();
            pageNumber = 0;
            loadList();
        }, 250);
    });
    els.prev.addEventListener('click', function () {
        if (pageNumber > 0) {
            pageNumber--;
            loadList();
        }
    });
    els.next.addEventListener('click', function () {
        if (pageNumber + 1 < totalPages) {
            pageNumber++;
            loadList();
        }
    });
    els.rows.addEventListener('click', function (event) {
        const row = event.target.closest('tr[data-event-id]');
        if (row) loadDetail(row.dataset.eventId);
    });
    els.rows.addEventListener('keydown', function (event) {
        const row = event.target.closest('tr[data-event-id]');
        if (row && (event.key === 'Enter' || event.key === ' ')) {
            event.preventDefault();
            loadDetail(row.dataset.eventId);
        }
    });
    $('events-detail-close').addEventListener('click', closeDetail);
    els.retry.addEventListener('click', async function () {
        if (!selectedId) return;
        els.retry.disabled = true;
        try {
            const updated = await Api.postJson(endpoint + '/' + encodeURIComponent(selectedId) + '/retry');
            if (pageNumber === 0 && matchesFilters(updated)) {
                const index = events.findIndex(function (event) { return event.eventId === updated.eventId; });
                if (index >= 0) events[index] = updated;
                else events.unshift(updated);
                renderRows();
            }
            await Promise.all([loadStats(), loadDetail(selectedId), loadList()]);
        } catch (error) {
            showError('Không thể xử lý lại sự kiện: ' + error.message);
            els.retry.disabled = false;
        }
    });
    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && !els.detail.hidden) closeDetail();
    });
    window.addEventListener('eduhub:view-change', function (event) {
        if (event.detail.view === 'events') activate();
        else deactivate();
    });
})();
