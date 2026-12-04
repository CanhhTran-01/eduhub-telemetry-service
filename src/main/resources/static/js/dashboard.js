(function () {
    'use strict';

    const API_ROOT = '/api/ai-usage-logs';
    const $ = function (id) { return document.getElementById(id); };
    const els = {
        dashboard: $('home-dashboard'),
        alert: $('home-dashboard-alert'),
        loading: $('home-dashboard-loading'),
        trend: $('home-trend-chart'),
        models: $('home-top-models'),
        users: $('home-top-users'),
        errors: $('home-recent-errors')
    };
    const statusLabels = {
        SUCCESS: 'Thành công',
        ERROR: 'Lỗi',
        TIMEOUT: 'Hết thời gian chờ',
        CANCELLED: 'Đã hủy'
    };
    const sourceLabels = { EDUHUB: 'EduGPT', SELF: 'LocalGPT' };
    let loadController = null;

    function number(value) {
        const parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : 0;
    }

    function formatNumber(value) {
        return new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(number(value));
    }

    function formatCompact(value) {
        return DashboardUi.formatCompact(number(value));
    }

    function formatChartTick(value) {
        return value >= 1e6 ? (value / 1e6).toFixed(1) + 'M'
            : value >= 1e3 ? (value / 1e3).toFixed(1) + 'K' : String(Math.round(value));
    }

    function localDateValue(date) {
        return date.getFullYear() + '-' + String(date.getMonth() + 1).padStart(2, '0') + '-' +
            String(date.getDate()).padStart(2, '0');
    }

    function rangeParams() {
        const end = new Date();
        const start = new Date(end.getFullYear(), end.getMonth(), end.getDate());
        start.setDate(start.getDate() - 6);
        const params = new URLSearchParams({
            from: start.toISOString(),
            to: new Date(end.getFullYear(), end.getMonth(), end.getDate(), 23, 59, 59, 999).toISOString()
        });
        return params;
    }

    function request(path, params, extra, signal) {
        const query = new URLSearchParams(params);
        Object.keys(extra || {}).forEach(function (key) { query.set(key, String(extra[key])); });
        return Api.getJson(API_ROOT + path + '?' + query.toString(), { signal: signal, cache: 'no-store' });
    }

    function svgNode(name, attrs, text) {
        const node = document.createElementNS('http://www.w3.org/2000/svg', name);
        Object.keys(attrs || {}).forEach(function (key) { node.setAttribute(key, attrs[key]); });
        if (text != null) node.textContent = text;
        return node;
    }

    function renderTrend(requests) {
        const svg = els.trend;
        svg.replaceChildren();
        const start = new Date();
        start.setHours(0, 0, 0, 0);
        start.setDate(start.getDate() - 6);
        const points = [];
        for (let index = 0; index < 7; index++) {
            const date = new Date(start);
            date.setDate(start.getDate() + index);
            points.push({ key: localDateValue(date), date: date, requests: 0, errors: 0 });
        }
        const pointByDate = new Map(points.map(function (point) { return [point.key, point]; }));
        (requests || []).forEach(function (item) {
            const point = pointByDate.get(localDateValue(new Date(item.bucket)));
            if (point) point.requests = number(item.requestCount);
        });
        const empty = !points.some(function (point) { return point.requests > 0; });
        DashboardUi.setEmptyState(svg.closest('.home-chart-wrap'), empty);
        if (empty) return;
        const width = 520;
        const height = 190;
        const left = 34;
        const top = 8;
        const bottom = 22;
        const plotHeight = height - top - bottom;
        const maxValue = Math.max(1, ...points.map(function (point) { return point.requests; }));
        for (let tick = 0; tick <= 3; tick++) {
            const y = top + plotHeight * tick / 3;
            svg.appendChild(svgNode('line', {
                x1: left, y1: y, x2: width, y2: y, class: 'home-chart-grid'
            }));
            svg.appendChild(svgNode('text', {
                x: 0, y: y + 4, class: 'home-chart-axis'
            }, formatChartTick(maxValue * (1 - tick / 3))));
        }

        const groupWidth = (width - left) / points.length;
        points.forEach(function (point, index) {
            const x = left + index * groupWidth + groupWidth * .18;
            const barWidth = groupWidth * .64;
            const barHeight = plotHeight * point.requests / maxValue;
            svg.appendChild(svgNode('rect', {
                x: x, y: top + plotHeight - barHeight, width: barWidth, height: barHeight,
                rx: 3, class: 'home-chart-bar'
            }));
            svg.appendChild(svgNode('text', {
                x: x + barWidth / 2, y: height - 6, 'text-anchor': 'middle', class: 'home-chart-axis'
            }, point.date.getDate() + '/' + (point.date.getMonth() + 1)));
        });
    }

    function renderRankings(container, groups, type) {
        container.replaceChildren();
        const items = (groups || []).slice(0, 5);
        DashboardUi.setEmptyState(container, !items.length);
        if (!items.length) return;
        const maxRequests = Math.max(1, ...items.map(function (item) { return number(item.requestCount); }));
        items.forEach(function (item) {
            const row = document.createElement('div');
            row.className = 'home-ranking-row';
            const label = document.createElement('span');
            label.className = 'home-ranking-label';
            label.textContent = item.key || '(không xác định)';
            label.title = label.textContent;
            const track = document.createElement('span');
            track.className = 'home-ranking-track';
            const fill = document.createElement('span');
            fill.className = 'home-ranking-fill home-ranking-' + type;
            fill.style.width = (number(item.requestCount) / maxRequests * 100) + '%';
            track.appendChild(fill);
            const count = document.createElement('strong');
            count.textContent = formatNumber(item.requestCount);
            row.append(label, track, count);
            container.appendChild(row);
        });
    }

    function appendCell(row, value) {
        const cell = document.createElement('td');
        cell.textContent = value == null || value === '' ? '—' : String(value);
        row.appendChild(cell);
        return cell;
    }

    function renderErrors(page) {
        els.errors.replaceChildren();
        const items = page && page.items ? page.items : [];
        if (!items.length) {
            const row = document.createElement('tr');
            const cell = document.createElement('td');
            cell.colSpan = 8;
            cell.className = 'home-empty-cell';
            cell.textContent = 'Không có lỗi trong 7 ngày gần nhất.';
            row.appendChild(cell);
            els.errors.appendChild(row);
            return;
        }
        items.forEach(function (item) {
            const row = document.createElement('tr');
            const date = new Date(item.occurredAt);
            appendCell(row, Number.isNaN(date.getTime())
                ? item.occurredAt
                : new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'short' }).format(date));
            appendCell(row, item.userId);
            appendCell(row, item.feature);
            appendCell(row, item.model);
            appendCell(row, sourceLabels[item.source] || item.source);
            appendCell(row, formatNumber(number(item.promptTokens) + number(item.completionTokens)));
            appendCell(row, item.totalDurationMs == null ? '—' :
                (number(item.totalDurationMs) >= 1000
                    ? (number(item.totalDurationMs) / 1000).toFixed(1) + ' s'
                    : Math.round(number(item.totalDurationMs)) + ' ms'));
            const statusCell = appendCell(row, statusLabels[item.status] || item.status);
            const badge = document.createElement('span');
            badge.className = 'home-status-badge home-status-badge-' + String(item.status || '').toLowerCase();
            badge.textContent = statusCell.textContent + (item.errorMessage ? ': ' + item.errorMessage : '');
            statusCell.replaceChildren(badge);
            els.errors.appendChild(row);
        });
    }

    function showAlert(message) {
        els.alert.textContent = message;
        els.alert.hidden = !message;
    }

    async function loadDashboard() {
        if (loadController) loadController.abort();
        const controller = new AbortController();
        loadController = controller;
        const params = rangeParams();
        els.loading.hidden = false;
        DashboardUi.setLoading(els.dashboard, true);
        showAlert('');
        try {
            const results = await Promise.all([
                request('/stats', params, null, controller.signal),
                request('/trends', params, { interval: 'DAY' }, controller.signal),
                request('/top-models', params, { limit: 5 }, controller.signal),
                request('/top-users', params, { limit: 5 }, controller.signal),
                request('/errors', params, { page: 0, size: 5 }, controller.signal)
            ]);
            if (loadController !== controller || controller.signal.aborted) return;
            const summary = results[0];
            const unsuccessful = number(summary.errorCount) + number(summary.timeoutCount) + number(summary.cancelledCount);
            const totalTokens = number(summary.totalPromptTokens) + number(summary.totalCompletionTokens);
            $('home-total-requests').textContent = formatNumber(summary.totalRequests);
            $('home-total-requests-note').textContent = formatNumber(summary.successCount) + ' yêu cầu thành công';
            $('home-total-tokens').textContent = formatCompact(totalTokens);
            $('home-total-tokens-note').textContent = formatNumber(summary.totalPromptTokens) + ' đầu vào · ' +
                formatNumber(summary.totalCompletionTokens) + ' đầu ra';
            $('home-average-duration').textContent = summary.averageTotalDurationMs == null
                ? '—'
                : number(summary.averageTotalDurationMs) >= 1000
                    ? (number(summary.averageTotalDurationMs) / 1000).toFixed(2) + ' s'
                    : Math.round(number(summary.averageTotalDurationMs)) + ' ms';
            $('home-average-speed').textContent = summary.averageTokensPerSecond == null
                ? 'Thời gian trung bình mỗi yêu cầu'
                : number(summary.averageTokensPerSecond).toFixed(1) + ' token / giây';
            $('home-unsuccessful-rate').textContent = number(summary.totalRequests)
                ? (unsuccessful / number(summary.totalRequests) * 100).toFixed(1) + '%'
                : '0.0%';
            $('home-unsuccessful-note').textContent = formatNumber(unsuccessful) + ' yêu cầu chưa thành công';
            const hasRequests = number(summary.totalRequests) > 0;
            DashboardUi.setEmptyState([$('home-total-requests'), $('home-total-requests-note')], !hasRequests);
            DashboardUi.setEmptyState([$('home-total-tokens'), $('home-total-tokens-note')], !hasRequests);
            DashboardUi.setEmptyState([$('home-unsuccessful-rate'), $('home-unsuccessful-note')], !hasRequests);
            DashboardUi.setEmptyState([$('home-average-duration'), $('home-average-speed')],
                !hasRequests || summary.averageTotalDurationMs == null || !Number.isFinite(Number(summary.averageTotalDurationMs)));
            renderTrend(results[1]);
            renderRankings(els.models, results[2], 'model');
            renderRankings(els.users, results[3], 'user');
            renderErrors(results[4]);
        } catch (error) {
            if (loadController !== controller || controller.signal.aborted) return;
            controller.abort();
            showAlert('Không thể tải dữ liệu tổng quan. ' +
                (error instanceof Error ? error.message : 'Lỗi API không xác định'));
        } finally {
            if (loadController === controller) {
                await DashboardUi.finishLoading(els.dashboard, controller.signal);
                if (loadController === controller) {
                    loadController = null;
                    els.loading.hidden = true;
                    DashboardUi.setLoading(els.dashboard, false);
                }
            }
        }
    }

    window.addEventListener('eduhub:view-change', function (event) {
        if (event.detail.view === 'home') {
            loadDashboard();
        } else if (loadController) {
            loadController.abort();
            loadController = null;
            els.loading.hidden = true;
            DashboardUi.setLoading(els.dashboard, false);
        }
    });
})();
