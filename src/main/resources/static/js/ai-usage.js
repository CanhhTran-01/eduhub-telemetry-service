/*
 * AI Usage Monitoring dashboard. Uses the existing JSON API wrapper and native SVG
 * so the analytics page does not add a third-party chart dependency.
 */
(function () {
    'use strict';

    const API_ROOT = '/api/ai-usage-logs';
    const ERROR_PAGE_SIZE = 8;
    const SOURCE_LABELS = { EDUHUB: 'EduGPT', SELF: 'LocalGPT' };
    const STATUS_LABELS = {
        SUCCESS: 'Thành công',
        ERROR: 'Lỗi',
        TIMEOUT: 'Hết thời gian chờ',
        CANCELLED: 'Đã hủy'
    };
    const $ = function (id) { return document.getElementById(id); };
    const els = {
        dashboard: $('ai-usage-dashboard'),
        homeDashboard: $('home-dashboard'),
        chat: $('chat-shell'),
        chatNav: $('chat-nav-item'),
        homeNav: $('home-nav-item'),
        usageNav: $('usage-nav-item'),
        preset: $('usage-range-preset'),
        form: $('usage-filter-form'),
        from: $('filter-from'),
        to: $('filter-to'),
        userId: $('filter-user-id'),
        model: $('filter-model'),
        feature: $('filter-feature'),
        source: $('filter-source'),
        status: $('filter-status'),
        reset: $('usage-reset-filters'),
        alert: $('usage-dashboard-alert'),
        loading: $('usage-dashboard-loading'),
        trendChart: $('usage-trend-chart'),
        breakdownChart: $('usage-breakdown-chart'),
        breakdownLegend: $('usage-breakdown-legend'),
        usersBody: $('top-users-body'),
        modelsBody: $('top-models-body'),
        errorsBody: $('usage-errors-body'),
        errorPageInfo: $('usage-error-page-info'),
        errorPrev: $('usage-errors-prev'),
        errorNext: $('usage-errors-next'),
        allLogsTab: $('usage-all-logs-tab'),
        errorsTab: $('usage-errors-tab')
    };
    const state = {
        filters: null,
        overview: null,
        errorPage: 0,
        logMode: 'all',
        breakdown: 'features',
        catalog: { models: new Set(), features: new Set(), sources: new Set() },
        loading: false
    };

    function number(value) {
        const parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : 0;
    }

    function formatNumber(value) {
        return new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(number(value));
    }

    function formatCompact(value) {
        return new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 }).format(number(value));
    }

    function formatDuration(value) {
        if (value == null || !Number.isFinite(Number(value))) return '—';
        const ms = Number(value);
        return ms >= 1000 ? (ms / 1000).toFixed(ms >= 10000 ? 1 : 2) + ' s' : Math.round(ms) + ' ms';
    }

    function localDateValue(date) {
        const year = date.getFullYear();
        const month = String(date.getMonth() + 1).padStart(2, '0');
        const day = String(date.getDate()).padStart(2, '0');
        return year + '-' + month + '-' + day;
    }

    function setRange(days) {
        const end = new Date();
        const start = new Date(end.getFullYear(), end.getMonth(), end.getDate());
        start.setDate(start.getDate() - days + 1);
        els.from.value = localDateValue(start);
        els.to.value = localDateValue(end);
    }

    function setPresetRange() {
        const presets = { '7d': 7, '14d': 14, '30d': 30 };
        if (presets[els.preset.value]) setRange(presets[els.preset.value]);
    }

    function readFilters() {
        return {
            from: els.from.value,
            to: els.to.value,
            userId: els.userId.value.trim(),
            model: els.model.value,
            feature: els.feature.value,
            source: els.source.value,
            status: els.status.value
        };
    }

    function filtersToParams(filters, overrides) {
        const values = Object.assign({}, filters, overrides || {});
        const params = new URLSearchParams();
        if (values.from) {
            const start = new Date(values.from + 'T00:00:00');
            params.set('from', start.toISOString());
        }
        if (values.to) {
            const end = new Date(values.to + 'T23:59:59.999');
            params.set('to', end.toISOString());
        }
        if (values.userId) params.set('userId', values.userId);
        if (values.model) params.set('model', values.model);
        if (values.feature) params.set('feature', values.feature);
        if (values.source) params.set('source', values.source);
        if (values.status) params.set('status', values.status);
        ['interval', 'page', 'size', 'limit'].forEach(function (key) {
            if (values[key] != null) params.set(key, String(values[key]));
        });
        return params;
    }

    function request(path, filters, overrides) {
        const params = filtersToParams(filters, overrides);
        const query = params.toString();
        return Api.getJson(API_ROOT + path + (query ? '?' + query : ''));
    }

    function setLoading(loading) {
        state.loading = loading;
        els.loading.hidden = !loading;
        els.form.querySelectorAll('button').forEach(function (button) { button.disabled = loading; });
        els.allLogsTab.disabled = loading;
        els.errorsTab.disabled = loading;
        els.reset.disabled = loading;
    }

    function showAlert(message) {
        els.alert.textContent = message;
        els.alert.hidden = !message;
    }

    function populateSelect(select, label, values, selected, formatOption) {
        const options = [new Option(label, '')];
        values.forEach(function (value) {
            if (value != null && String(value).trim()) {
                const key = String(value);
                options.push(new Option(formatOption ? formatOption(key) : key, key));
            }
        });
        select.replaceChildren.apply(select, options);
        if (selected && Array.from(select.options).some(function (option) { return option.value === selected; })) {
            select.value = selected;
        }
    }

    function initializeFilterOptions(breakdown) {
        ['models', 'features', 'sources'].forEach(function (category) {
            (breakdown[category] || []).forEach(function (item) {
                if (item.key != null && String(item.key).trim()) state.catalog[category].add(String(item.key));
            });
        });
        populateSelect(els.model, 'Tất cả model', Array.from(state.catalog.models), state.filters.model);
        populateSelect(els.feature, 'Tất cả tính năng', Array.from(state.catalog.features), state.filters.feature);
        populateSelect(els.source, 'Mọi nguồn', Array.from(state.catalog.sources), state.filters.source,
            function (source) { return SOURCE_LABELS[source] || source; });
    }

    function summaryTokens(summary) {
        return number(summary.totalPromptTokens) + number(summary.totalCompletionTokens);
    }

    function renderSummary(summary) {
        const total = number(summary.totalRequests);
        const unsuccessful = number(summary.errorCount) + number(summary.timeoutCount) + number(summary.cancelledCount);
        const tokens = summaryTokens(summary);
        $('kpi-requests').textContent = formatNumber(total);
        $('kpi-tokens').textContent = formatCompact(tokens);
        $('kpi-duration').textContent = formatDuration(summary.averageTotalDurationMs);
        $('kpi-error-rate').textContent = total ? (unsuccessful / total * 100).toFixed(1) + '%' : '0.0%';
        $('kpi-requests-note').textContent = formatNumber(summary.successCount) + ' yêu cầu thành công';
        $('kpi-tokens-note').textContent = formatNumber(summary.totalPromptTokens) + ' đầu vào · ' +
            formatNumber(summary.totalCompletionTokens) + ' đầu ra';
        $('kpi-duration-note').textContent = summary.averageTokensPerSecond == null
            ? 'Trung bình mỗi yêu cầu'
            : Number(summary.averageTokensPerSecond).toFixed(1) + ' token / giây';
        $('kpi-error-note').textContent = formatNumber(unsuccessful) + ' yêu cầu chưa thành công';
    }

    function dateKey(instant, interval) {
        const date = new Date(instant);
        if (!Number.isFinite(date.getTime())) return String(instant);
        if (interval === 'HOUR') {
            date.setUTCMinutes(0, 0, 0);
            return date.toISOString();
        }
        if (interval === 'MONTH') {
            date.setUTCDate(1);
            date.setUTCHours(0, 0, 0, 0);
            return date.toISOString().slice(0, 7);
        }
        date.setUTCHours(0, 0, 0, 0);
        if (interval === 'WEEK') {
            const day = (date.getUTCDay() + 6) % 7;
            date.setUTCDate(date.getUTCDate() - day);
        }
        return date.toISOString().slice(0, 10);
    }

    function mergeTrends(requests, errors, interval) {
        const data = new Map();
        (requests || []).forEach(function (item) {
            const key = dateKey(item.bucket, interval);
            data.set(key, {
                key: key,
                bucket: item.bucket,
                requests: number(item.requestCount),
                tokens: number(item.promptTokens) + number(item.completionTokens),
                errors: 0
            });
        });
        (errors || []).forEach(function (item) {
            const key = dateKey(item.bucket, interval);
            const point = data.get(key) || { key: key, bucket: item.bucket, requests: 0, tokens: 0, errors: 0 };
            point.errors += number(item.requestCount);
            data.set(key, point);
        });
        return Array.from(data.values()).sort(function (a, b) { return a.key.localeCompare(b.key); });
    }

    function svgNode(name, attrs, text) {
        const node = document.createElementNS('http://www.w3.org/2000/svg', name);
        Object.keys(attrs || {}).forEach(function (key) { node.setAttribute(key, attrs[key]); });
        if (text != null) node.textContent = text;
        return node;
    }

    function chartLabel(instant, interval) {
        const date = new Date(instant);
        if (!Number.isFinite(date.getTime())) return String(instant);
        const options = interval === 'HOUR'
            ? { month: 'short', day: 'numeric', hour: 'numeric' }
            : interval === 'MONTH'
                ? { month: 'short', year: '2-digit' }
                : { month: 'short', day: 'numeric' };
        return new Intl.DateTimeFormat('vi-VN', options).format(date);
    }

    function renderTrendChart(requests, errors, interval) {
        const points = mergeTrends(requests, errors, interval);
        const svg = els.trendChart;
        svg.replaceChildren();
        if (!points.length) {
            svg.appendChild(svgNode('text', { x: 480, y: 170, 'text-anchor': 'middle', class: 'usage-chart-empty' }, 'Chưa có dữ liệu trong khoảng thời gian này'));
            return;
        }

        const width = 960;
        const height = 340;
        const left = 48;
        const right = 14;
        const top = 18;
        const bottom = 42;
        const plotWidth = width - left - right;
        const plotHeight = height - top - bottom;
        const maxRequests = Math.max(0, ...points.map(function (item) { return item.requests; }));
        const axisMax = Math.max(1, maxRequests);

        for (let tick = 0; tick <= 4; tick++) {
            const ratio = tick / 4;
            const y = top + ratio * plotHeight;
            svg.appendChild(svgNode('line', {
                x1: left, y1: y, x2: width - right, y2: y, class: 'usage-chart-grid'
            }));
            svg.appendChild(svgNode('text', {
                x: left - 9, y: y + 4, 'text-anchor': 'end', class: 'usage-chart-axis'
            }, formatNumber(Math.ceil(maxRequests * (1 - ratio)))));
        }
        const groupWidth = plotWidth / points.length;
        const seriesWidth = Math.min(24, groupWidth * .31);
        const gap = Math.min(7, groupWidth * .08);
        const labelStep = Math.max(1, Math.ceil(points.length / 7));
        points.forEach(function (item, index) {
            const center = left + index * groupWidth + groupWidth / 2;
            const requestHeight = plotHeight * item.requests / axisMax;
            const errorHeight = plotHeight * item.errors / axisMax;
            const baseY = top + plotHeight;
            svg.appendChild(svgNode('rect', {
                x: center - seriesWidth - gap / 2,
                y: baseY - requestHeight,
                width: seriesWidth,
                height: requestHeight,
                rx: 3,
                class: 'usage-chart-bar-requests'
            }));
            svg.appendChild(svgNode('rect', {
                x: center + gap / 2,
                y: baseY - errorHeight,
                width: seriesWidth,
                height: errorHeight,
                rx: 3,
                class: 'usage-chart-bar-errors'
            }));
            if (index % labelStep === 0 || index === points.length - 1) {
                svg.appendChild(svgNode('text', {
                    x: center, y: height - 14, 'text-anchor': 'middle', class: 'usage-chart-axis'
                }, chartLabel(item.bucket, interval)));
            }
        });
    }

    function renderBreakdown(category) {
        if (!state.overview) return;
        let groups = (state.overview.breakdown[category] || []).slice();
        groups = groups.filter(function (item) { return number(item.requestCount) > 0; });
        groups.sort(function (a, b) { return number(b.requestCount) - number(a.requestCount); });
        const max = groups.length ? number(groups[0].requestCount) : 1;
        els.breakdownChart.replaceChildren();
        els.breakdownLegend.replaceChildren();
        if (!groups.length) {
            const empty = document.createElement('p');
            empty.className = 'usage-breakdown-empty';
            empty.textContent = 'Chưa có dữ liệu cho nhóm này';
            els.breakdownChart.appendChild(empty);
            return;
        }
        groups.forEach(function (item) {
            const value = number(item.requestCount);
            const row = document.createElement('div');
            row.className = 'usage-breakdown-row';
            const name = document.createElement('span');
            name.className = 'usage-breakdown-name';
            name.textContent = category === 'sources'
                ? (SOURCE_LABELS[item.key] || item.key || '(không xác định)')
                : (item.key || '(không xác định)');
            name.title = name.textContent;
            const track = document.createElement('span');
            track.className = 'usage-breakdown-bar';
            const fill = document.createElement('i');
            fill.style.width = (value / max * 100) + '%';
            track.appendChild(fill);
            const amount = document.createElement('span');
            amount.className = 'usage-breakdown-value';
            amount.textContent = formatNumber(value);
            row.append(name, track, amount);
            els.breakdownChart.appendChild(row);
        });
    }

    function sortGroups(groups) {
        return (groups || []).slice().sort(function (a, b) {
            return number(b.requestCount) - number(a.requestCount);
        }).slice(0, 5);
    }

    function renderEmptyRow(body, colspan, message) {
        const row = document.createElement('tr');
        const cell = document.createElement('td');
        cell.colSpan = colspan;
        cell.className = 'usage-table-empty';
        cell.textContent = message;
        row.appendChild(cell);
        body.replaceChildren(row);
    }

    function addTextCell(row, value, className, title) {
        const cell = document.createElement('td');
        if (className) cell.className = className;
        cell.textContent = value == null || value === '' ? '—' : String(value);
        if (title) cell.title = title;
        row.appendChild(cell);
        return cell;
    }

    function renderRankings() {
        if (!state.overview) return;
        const users = sortGroups(state.overview.topUsers);
        const models = sortGroups(state.overview.topModels);
        renderRankingBars(els.usersBody, users);
        renderRankingBars(els.modelsBody, models);
    }

    function renderRankingBars(container, groups) {
        container.replaceChildren();
        if (!groups.length) {
            const empty = document.createElement('p');
            empty.className = 'usage-breakdown-empty';
            empty.textContent = 'Chưa có dữ liệu cho bộ lọc này.';
            container.appendChild(empty);
            return;
        }
        const max = number(groups[0].requestCount) || 1;
        groups.forEach(function (item) {
            const row = document.createElement('div');
            row.className = 'usage-ranking-row';
            const label = document.createElement('span');
            label.className = 'usage-ranking-label';
            label.textContent = item.key || '(không xác định)';
            label.title = label.textContent;
            const track = document.createElement('span');
            track.className = 'usage-ranking-bar';
            const fill = document.createElement('i');
            fill.style.width = (number(item.requestCount) / max * 100) + '%';
            track.appendChild(fill);
            const count = document.createElement('strong');
            count.textContent = formatNumber(item.requestCount);
            row.append(label, track, count);
            container.appendChild(row);
        });
    }

    function statusClass(status) {
        return {
            ERROR: 'usage-status-error',
            TIMEOUT: 'usage-status-timeout',
            CANCELLED: 'usage-status-cancelled',
            SUCCESS: 'usage-status-success'
        }[status] || 'usage-status-cancelled';
    }

    function renderErrors(page) {
        const items = page && Array.isArray(page.items) ? page.items : [];
        const total = number(page && page.totalElements);
        const totalPages = number(page && page.totalPages);
        const currentPage = number(page && page.page);
        const emptyMessage = state.logMode === 'errors'
            ? 'Không có yêu cầu chưa thành công khớp với bộ lọc.'
            : 'Không có bản ghi khớp với bộ lọc.';
        if (!items.length) renderEmptyRow(els.errorsBody, 8, emptyMessage);
        else {
            const rows = items.map(function (item) {
                const row = document.createElement('tr');
                const occurred = item.occurredAt ? new Intl.DateTimeFormat('vi-VN', {
                    dateStyle: 'medium', timeStyle: 'short'
                }).format(new Date(item.occurredAt)) : '—';
                addTextCell(row, occurred);
                addTextCell(row, item.userId || '(unknown)', '', item.userId || '(unknown)');
                addTextCell(row, item.feature || '—', '', item.feature || '—');
                addTextCell(row, item.model || '—', '', item.model || '—');
                const sourceLabel = SOURCE_LABELS[item.source] || item.source || '—';
                addTextCell(row, sourceLabel, '', sourceLabel);
                addTextCell(row, formatNumber(number(item.promptTokens) + number(item.completionTokens)));
                addTextCell(row, formatDuration(item.totalDurationMs));
                const status = document.createElement('td');
                const badge = document.createElement('span');
                badge.className = 'usage-status-badge ' + statusClass(item.status);
                badge.textContent = STATUS_LABELS[item.status] || item.status || 'Không rõ';
                if (item.errorMessage) badge.textContent += ': ' + item.errorMessage;
                status.appendChild(badge);
                row.appendChild(status);
                return row;
            });
            els.errorsBody.replaceChildren.apply(els.errorsBody, rows);
        }
        els.errorPageInfo.textContent = total
            ? 'Trang ' + (currentPage + 1) + ' / ' + Math.max(totalPages, 1) + ' · ' + formatNumber(total) + ' bản ghi'
            : 'Không có bản ghi';
        els.errorPrev.disabled = !total || currentPage <= 0 || state.loading;
        els.errorNext.disabled = !total || currentPage + 1 >= totalPages || state.loading;
        els.allLogsTab.classList.toggle('is-active', state.logMode === 'all');
        els.allLogsTab.setAttribute('aria-selected', String(state.logMode === 'all'));
        els.errorsTab.classList.toggle('is-active', state.logMode === 'errors');
        els.errorsTab.setAttribute('aria-selected', String(state.logMode === 'errors'));
    }

    async function fetchPrefix(path, filters, count) {
        if (!count) return { items: [], totalElements: 0 };
        const pageSize = Math.min(count, 200);
        const pages = Math.ceil(count / pageSize);
        const responses = await Promise.all(Array.from({ length: pages }, function (_, page) {
            return request(path, filters, { page: page, size: pageSize });
        }));
        return {
            items: responses.reduce(function (items, response) { return items.concat(response.items || []); }, []).slice(0, count),
            totalElements: responses.length ? number(responses[0].totalElements) : 0
        };
    }

    async function fetchErrorPage(filters, pageNumber) {
        if (filters.status === 'SUCCESS') {
            return { items: [], page: 0, size: ERROR_PAGE_SIZE, totalElements: 0, totalPages: 0 };
        }
        if (filters.status) {
            return request('', filters, { page: pageNumber, size: ERROR_PAGE_SIZE });
        }
        const candidateCount = (pageNumber + 1) * ERROR_PAGE_SIZE;
        const cancelledFilters = Object.assign({}, filters, { status: 'CANCELLED' });
        const [failures, cancellations] = await Promise.all([
            fetchPrefix('/errors', filters, candidateCount),
            fetchPrefix('', cancelledFilters, candidateCount)
        ]);
        const totalElements = failures.totalElements + cancellations.totalElements;
        const items = failures.items.concat(cancellations.items).sort(function (a, b) {
            return new Date(b.occurredAt).getTime() - new Date(a.occurredAt).getTime();
        }).slice(pageNumber * ERROR_PAGE_SIZE, (pageNumber + 1) * ERROR_PAGE_SIZE);
        return {
            items: items,
            page: pageNumber,
            size: ERROR_PAGE_SIZE,
            totalElements: totalElements,
            totalPages: Math.ceil(totalElements / ERROR_PAGE_SIZE)
        };
    }

    function fetchLogPage(filters, pageNumber, mode) {
        return mode === 'errors'
            ? fetchErrorPage(filters, pageNumber)
            : request('', filters, { page: pageNumber, size: ERROR_PAGE_SIZE });
    }

    async function loadOverview(filters, pageNumber) {
        if (filters.from && filters.to && filters.from > filters.to) {
            showAlert('Ngày bắt đầu phải trước hoặc cùng ngày kết thúc.');
            return;
        }
        const interval = 'DAY';
        const baseTrendOverrides = { interval: interval };
        const errorTrendOverrides = { interval: interval, status: 'ERROR' };
        const errorPage = pageNumber || 0;
        showAlert('');
        setLoading(true);
        try {
            const results = await Promise.all([
                request('/summary', filters),
                request('/trends', filters, baseTrendOverrides),
                request('/trends', filters, errorTrendOverrides),
                request('/trends', filters, Object.assign({}, errorTrendOverrides, { status: 'TIMEOUT' })),
                request('/breakdown', filters),
                request('/top-users', filters, { limit: 5 }),
                request('/top-models', filters, { limit: 5 }),
                fetchLogPage(filters, errorPage, state.logMode)
            ]);
            state.filters = filters;
            state.overview = {
                summary: results[0],
                trends: results[1],
                errorTrends: results[2].concat(results[3]),
                breakdown: results[4],
                topUsers: results[5],
                topModels: results[6],
                errorPage: results[7]
            };
            state.errorPage = errorPage;
            initializeFilterOptions(results[4]);
            renderSummary(results[0]);
            renderTrendChart(results[1], state.overview.errorTrends, interval);
            renderBreakdown(state.breakdown);
            renderRankings();
            renderErrors(results[7]);
        } catch (error) {
            const message = error instanceof Error ? error.message : 'Lỗi API không xác định';
            showAlert('Không thể tải dữ liệu AI Usage. ' + message);
        } finally {
            setLoading(false);
            if (state.overview) renderErrors(state.overview.errorPage);
        }
    }

    async function loadErrorPage(pageNumber) {
        if (!state.filters || state.loading) return;
        showAlert('');
        setLoading(true);
        try {
            const page = await fetchLogPage(state.filters, pageNumber, state.logMode);
            state.errorPage = pageNumber;
            state.overview.errorPage = page;
            renderErrors(page);
        } catch (error) {
            showAlert('Không thể tải trang bản ghi. ' +
                (error instanceof Error ? error.message : 'Lỗi API không xác định'));
        } finally {
            setLoading(false);
            if (state.overview) renderErrors(state.overview.errorPage);
        }
    }

    function activateView(view) {
        const home = view === 'home';
        const usage = view === 'usage';
        document.body.classList.toggle('is-dashboard', view !== 'chat');
        els.homeDashboard.hidden = !home;
        els.dashboard.hidden = !usage;
        els.chat.hidden = view !== 'chat';
        [[els.homeNav, home], [els.usageNav, usage], [els.chatNav, view === 'chat']].forEach(function (item) {
            item[0].classList.toggle('is-active', item[1]);
            if (item[1]) item[0].setAttribute('aria-current', 'page');
            else item[0].removeAttribute('aria-current');
        });
        if (usage && !state.overview && !state.loading) {
            loadOverview(readFilters(), 0);
        }
        if (view === 'chat') {
            window.dispatchEvent(new Event('eduhub:show-chat'));
        }
    }

    els.homeNav.addEventListener('click', function () { activateView('home'); });
    els.chatNav.addEventListener('click', function () { activateView('chat'); });
    els.usageNav.addEventListener('click', function () { activateView('usage'); });
    els.preset.addEventListener('change', function () {
        setPresetRange();
        if (state.overview) loadOverview(readFilters(), 0);
    });
    els.form.addEventListener('submit', function (event) {
        event.preventDefault();
        loadOverview(readFilters(), 0);
    });
    [els.userId, els.model, els.feature, els.source, els.status].forEach(function (control) {
        control.addEventListener('change', function () {
            if (state.overview && !state.loading) loadOverview(readFilters(), 0);
        });
    });
    els.reset.addEventListener('click', function () {
        els.preset.value = '7d';
        setPresetRange();
        els.userId.value = '';
        els.model.value = '';
        els.feature.value = '';
        els.source.value = '';
        els.status.value = '';
        loadOverview(readFilters(), 0);
    });
    document.querySelectorAll('[data-breakdown]').forEach(function (tab) {
        tab.addEventListener('click', function () {
            state.breakdown = tab.dataset.breakdown;
            document.querySelectorAll('[data-breakdown]').forEach(function (item) {
                const active = item === tab;
                item.classList.toggle('is-active', active);
                item.setAttribute('aria-selected', String(active));
            });
            renderBreakdown(state.breakdown);
        });
    });
    els.errorPrev.addEventListener('click', function () {
        if (!state.filters || state.errorPage <= 0 || state.loading) return;
        loadErrorPage(state.errorPage - 1);
    });
    els.errorNext.addEventListener('click', function () {
        if (!state.filters || state.loading || !state.overview) return;
        loadErrorPage(state.errorPage + 1);
    });
    [els.allLogsTab, els.errorsTab].forEach(function (tab) {
        tab.addEventListener('click', function () {
            const mode = tab === els.errorsTab ? 'errors' : 'all';
            if (state.logMode === mode || state.loading) return;
            state.logMode = mode;
            state.errorPage = 0;
            if (state.filters) loadErrorPage(0);
            else renderErrors({ items: [], totalElements: 0, totalPages: 0, page: 0 });
        });
    });

    setPresetRange();
})();
