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
        trendWrap: $('usage-chart-wrap'),
        trendTooltip: $('usage-trend-tooltip'),
        tooltipDate: $('usage-tooltip-date'),
        tooltipRequests: $('usage-tooltip-requests'),
        tooltipErrors: $('usage-tooltip-errors'),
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
    let activeTrendPoint = null;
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

    function request(path, filters, overrides, signal) {
        const params = filtersToParams(filters, overrides);
        const query = params.toString();
        return Api.getJson(API_ROOT + path + (query ? '?' + query : ''), { signal: signal, cache: 'no-store' });
    }

    function setLoading(loading, logsOnly) {
        if (loading) hideTrendTooltip();
        state.loading = loading;
        els.loading.hidden = !loading;
        DashboardUi.setLoading(els.dashboard, false);
        if (loading) {
            const scope = logsOnly ? els.errorsBody.closest('[data-skeleton]') : els.dashboard;
            DashboardUi.setLoading(scope, true);
        }
        els.form.querySelectorAll('button').forEach(function (button) { button.disabled = loading; });
        els.allLogsTab.disabled = loading;
        els.errorsTab.disabled = loading;
        els.reset.disabled = loading;
        if (loading) {
            els.errorPrev.disabled = true;
            els.errorNext.disabled = true;
        }
    }

    function cancelLoading() {
        if (loadController) loadController.abort();
        loadController = null;
        setLoading(false);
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
        const hasRequests = total > 0;
        DashboardUi.setEmptyState([$('kpi-requests'), $('kpi-requests-note')], !hasRequests);
        DashboardUi.setEmptyState([$('kpi-tokens'), $('kpi-tokens-note')], !hasRequests);
        DashboardUi.setEmptyState([$('kpi-error-rate'), $('kpi-error-note')], !hasRequests);
        DashboardUi.setEmptyState([$('kpi-duration'), $('kpi-duration-note')],
            !hasRequests || summary.averageTotalDurationMs == null || !Number.isFinite(Number(summary.averageTotalDurationMs)));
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
        if (interval === 'DAY' && state.filters && state.filters.from && state.filters.to) {
            const date = new Date(state.filters.from + 'T00:00:00Z');
            const end = new Date(state.filters.to + 'T00:00:00Z');
            while (date <= end) {
                const bucket = date.toISOString();
                const key = dateKey(bucket, interval);
                data.set(key, { key: key, bucket: bucket, requests: 0, tokens: 0, errors: 0 });
                date.setUTCDate(date.getUTCDate() + 1);
            }
        }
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
        if (interval === 'DAY') return date.getDate() + '/' + (date.getMonth() + 1);
        const options = interval === 'HOUR'
            ? { month: 'short', day: 'numeric', hour: 'numeric' }
            : interval === 'MONTH'
                ? { month: 'short', year: '2-digit' }
                : { month: 'short', day: 'numeric' };
        return new Intl.DateTimeFormat('vi-VN', options).format(date);
    }

    function hideTrendTooltip() {
        els.trendTooltip.hidden = true;
        if (activeTrendPoint) {
            activeTrendPoint.classList.remove('is-active');
            activeTrendPoint.removeAttribute('aria-describedby');
            activeTrendPoint = null;
        }
    }

    function showTrendTooltip(target, item, interval, series) {
        hideTrendTooltip();
        activeTrendPoint = target;
        target.classList.add('is-active');
        target.setAttribute('aria-describedby', els.trendTooltip.id);
        els.tooltipDate.textContent = chartLabel(item.bucket, interval);
        els.tooltipRequests.textContent = formatNumber(item.requests);
        els.tooltipErrors.textContent = formatNumber(item.errors);
        els.trendTooltip.dataset.series = series;
        els.trendTooltip.hidden = false;

        const wrap = els.trendWrap.getBoundingClientRect();
        const card = els.trendWrap.closest('.ref-card').getBoundingClientRect();
        const point = target.querySelector('.usage-point').getBoundingClientRect();
        const tooltip = els.trendTooltip.getBoundingClientRect();
        const minLeft = card.left + 10 - wrap.left;
        const maxLeft = card.right - 10 - wrap.left - tooltip.width;
        let desiredLeft = point.left + point.width / 2 - wrap.left - tooltip.width / 2;
        const above = point.top - wrap.top - tooltip.height - 12;
        const below = point.bottom - wrap.top + 12;
        const minTop = card.top + 10 - wrap.top;
        const maxTop = card.bottom - 10 - wrap.top - tooltip.height;
        let desiredTop = above;
        if (above < 0) {
            const rightSide = point.right - wrap.left + 12;
            const leftSide = point.left - wrap.left - tooltip.width - 12;
            if (below <= maxTop) desiredTop = below;
            else if (rightSide <= maxLeft || leftSide >= minLeft) {
                desiredLeft = rightSide <= maxLeft ? rightSide : leftSide;
                desiredTop = point.top + point.height / 2 - wrap.top - tooltip.height / 2;
            } else desiredTop = above >= minTop ? above : below;
        }
        els.trendTooltip.style.left = Math.max(minLeft, Math.min(desiredLeft, maxLeft)) + 'px';
        els.trendTooltip.style.top = Math.max(minTop, Math.min(desiredTop, maxTop)) + 'px';
    }

    function renderTrendChart(requests, errors, interval) {
        hideTrendTooltip();
        const dailyPoints = mergeTrends(requests, errors, interval);
        const step = interval === 'DAY' && dailyPoints.length > 14 ? 2 : 1;
        const points = [];
        const bucketCount = Math.ceil(dailyPoints.length / step);
        dailyPoints.forEach(function (point, index) {
            const bucketIndex = bucketCount - 1 - Math.floor((dailyPoints.length - 1 - index) / step);
            const bucket = points[bucketIndex] || { requests: 0, errors: 0 };
            bucket.bucket = point.bucket;
            bucket.requests += point.requests;
            bucket.errors += point.errors;
            points[bucketIndex] = bucket;
        });
        $('u-int').textContent = step === 2 ? 'mỗi 2 ngày' : 'theo ngày';
        const svg = els.trendChart;
        svg.replaceChildren();
        const empty = !points.some(function (point) { return point.requests > 0 || point.errors > 0; });
        DashboardUi.setEmptyState([svg.closest('.usage-chart-wrap'),
            els.dashboard.querySelector('.usage-trend-legend'), $('u-int')], empty);
        if (empty) return;

        const width = 520;
        const height = 190;
        const left = 34;
        const right = 16;
        const top = 8;
        const bottom = 22;
        const plotWidth = width - left - right;
        const plotHeight = height - top - bottom;
        const axisMax = Math.max(1, ...points.map(function (item) { return Math.max(item.requests, item.errors); }));

        for (let tick = 0; tick <= 3; tick++) {
            const ratio = tick / 3;
            const y = top + ratio * plotHeight;
            svg.appendChild(svgNode('line', {
                x1: left, y1: y, x2: width - right, y2: y, class: 'usage-chart-grid'
            }));
            svg.appendChild(svgNode('text', {
                x: 0, y: y + 4, class: 'usage-chart-axis'
            }, formatChartTick(axisMax * (1 - ratio))));
        }
        const pointX = function (index) {
            return left + (points.length === 1 ? plotWidth / 2 : index * plotWidth / (points.length - 1));
        };
        [
            { key: 'requests', label: 'Yêu cầu' },
            { key: 'errors', label: 'Lỗi' }
        ].forEach(function (series) {
            const coordinates = points.map(function (item, index) {
                return { x: pointX(index), y: top + plotHeight * (1 - item[series.key] / axisMax), item: item };
            });
            const path = coordinates.map(function (point, index) {
                return (index === 0 ? 'M' : 'L') + point.x + ' ' + point.y;
            }).join(' ');
            svg.appendChild(svgNode('path', { d: path, class: 'usage-line-' + series.key }));
            coordinates.forEach(function (point) {
                const target = svgNode('g', {
                    class: 'usage-point-target usage-point-target-' + series.key,
                    tabindex: 0,
                    'aria-label': chartLabel(point.item.bucket, interval) + ' · ' +
                        series.label + ': ' + formatNumber(point.item[series.key])
                });
                target.appendChild(svgNode('circle', {
                    cx: point.x, cy: point.y, r: 9, class: 'usage-point-hit'
                }));
                const marker = svgNode('circle', {
                    cx: point.x, cy: point.y, r: 3, class: 'usage-point usage-point-' + series.key
                });
                target.appendChild(marker);
                const show = function () { showTrendTooltip(target, point.item, interval, series.key); };
                target.addEventListener('pointerenter', show);
                target.addEventListener('pointerleave', function () {
                    if (document.activeElement !== target) hideTrendTooltip();
                });
                target.addEventListener('focus', show);
                target.addEventListener('blur', hideTrendTooltip);
                target.addEventListener('click', show);
                target.addEventListener('keydown', function (event) {
                    if (event.key === 'Escape') hideTrendTooltip();
                });
                svg.appendChild(target);
            });
        });
        const labelStep = Math.max(1, Math.ceil(points.length / 7));
        points.forEach(function (item, index) {
            if (index % labelStep === 0 || index === points.length - 1) {
                svg.appendChild(svgNode('text', {
                    x: pointX(index), y: height - 6, 'text-anchor': 'middle', class: 'usage-chart-axis'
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
        DashboardUi.setEmptyState(els.breakdownChart, !groups.length);
        if (!groups.length) return;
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
        DashboardUi.setEmptyState(container, !groups.length);
        if (!groups.length) return;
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
        if (!items.length) {
            const row = document.createElement('tr');
            const cell = document.createElement('td');
            cell.colSpan = 8;
            cell.className = 'usage-table-empty';
            cell.textContent = state.logMode === 'errors'
                ? 'Không có lỗi khớp với bộ lọc.'
                : 'Không có bản ghi khớp với bộ lọc.';
            row.appendChild(cell);
            els.errorsBody.replaceChildren(row);
        }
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
            : '0 bản ghi';
        els.errorPrev.disabled = !total || currentPage <= 0 || state.loading;
        els.errorNext.disabled = !total || currentPage + 1 >= totalPages || state.loading;
        updateLogTabs();
    }

    function updateLogTabs() {
        els.allLogsTab.classList.toggle('is-active', state.logMode === 'all');
        els.allLogsTab.setAttribute('aria-selected', String(state.logMode === 'all'));
        els.errorsTab.classList.toggle('is-active', state.logMode === 'errors');
        els.errorsTab.setAttribute('aria-selected', String(state.logMode === 'errors'));
    }

    async function fetchPrefix(path, filters, count, signal) {
        if (!count) return { items: [], totalElements: 0 };
        const pageSize = Math.min(count, 200);
        const pages = Math.ceil(count / pageSize);
        const responses = await Promise.all(Array.from({ length: pages }, function (_, page) {
            return request(path, filters, { page: page, size: pageSize }, signal);
        }));
        return {
            items: responses.reduce(function (items, response) { return items.concat(response.items || []); }, []).slice(0, count),
            totalElements: responses.length ? number(responses[0].totalElements) : 0
        };
    }

    async function fetchErrorPage(filters, pageNumber, signal) {
        if (filters.status === 'SUCCESS') {
            return { items: [], page: 0, size: ERROR_PAGE_SIZE, totalElements: 0, totalPages: 0 };
        }
        if (filters.status) {
            return request('', filters, { page: pageNumber, size: ERROR_PAGE_SIZE }, signal);
        }
        const candidateCount = (pageNumber + 1) * ERROR_PAGE_SIZE;
        const cancelledFilters = Object.assign({}, filters, { status: 'CANCELLED' });
        const [failures, cancellations] = await Promise.all([
            fetchPrefix('/errors', filters, candidateCount, signal),
            fetchPrefix('', cancelledFilters, candidateCount, signal)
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

    function fetchLogPage(filters, pageNumber, mode, signal) {
        return mode === 'errors'
            ? fetchErrorPage(filters, pageNumber, signal)
            : request('', filters, { page: pageNumber, size: ERROR_PAGE_SIZE }, signal);
    }

    async function loadOverview(filters, pageNumber) {
        cancelLoading();
        if (filters.from && filters.to && filters.from > filters.to) {
            showAlert('Ngày bắt đầu phải trước hoặc cùng ngày kết thúc.');
            return;
        }
        const interval = 'DAY';
        const baseTrendOverrides = { interval: interval };
        const errorTrendOverrides = { interval: interval, status: 'ERROR' };
        const errorPage = pageNumber || 0;
        const mode = state.logMode;
        const controller = new AbortController();
        loadController = controller;
        showAlert('');
        updateLogTabs();
        setLoading(true);
        try {
            const results = await Promise.all([
                request('/summary', filters, null, controller.signal),
                request('/trends', filters, baseTrendOverrides, controller.signal),
                request('/trends', filters, errorTrendOverrides, controller.signal),
                request('/trends', filters, Object.assign({}, errorTrendOverrides, { status: 'TIMEOUT' }), controller.signal),
                request('/breakdown', filters, null, controller.signal),
                request('/top-users', filters, { limit: 5 }, controller.signal),
                request('/top-models', filters, { limit: 5 }, controller.signal),
                fetchLogPage(filters, errorPage, mode, controller.signal)
            ]);
            if (loadController !== controller || controller.signal.aborted) return;
            state.filters = filters;
            state.overview = {
                summary: results[0],
                trends: results[1],
                errorTrends: results[2].concat(results[3]),
                breakdown: results[4],
                topUsers: results[5],
                topModels: results[6],
                errorPage: results[7],
                logMode: mode
            };
            state.errorPage = errorPage;
            initializeFilterOptions(results[4]);
            renderSummary(results[0]);
            renderTrendChart(results[1], state.overview.errorTrends, interval);
            renderBreakdown(state.breakdown);
            renderRankings();
            renderErrors(results[7]);
        } catch (error) {
            if (loadController !== controller || controller.signal.aborted) return;
            controller.abort();
            if (state.overview) state.logMode = state.overview.logMode;
            const message = error instanceof Error ? error.message : 'Lỗi API không xác định';
            showAlert('Không thể tải dữ liệu AI Usage. ' + message);
        } finally {
            if (loadController === controller) {
                await DashboardUi.finishLoading(els.dashboard, controller.signal);
                if (loadController === controller) {
                    loadController = null;
                    setLoading(false);
                    if (state.overview) renderErrors(state.overview.errorPage);
                }
            }
        }
    }

    async function loadErrorPage(pageNumber) {
        if (!state.filters || state.loading) return;
        const controller = new AbortController();
        loadController = controller;
        const mode = state.logMode;
        showAlert('');
        updateLogTabs();
        setLoading(true, true);
        try {
            const page = await fetchLogPage(state.filters, pageNumber, mode, controller.signal);
            if (loadController !== controller || controller.signal.aborted) return;
            state.errorPage = pageNumber;
            state.overview.errorPage = page;
            state.overview.logMode = mode;
            renderErrors(page);
        } catch (error) {
            if (loadController !== controller || controller.signal.aborted) return;
            controller.abort();
            state.logMode = state.overview.logMode;
            showAlert('Không thể tải trang bản ghi. ' +
                (error instanceof Error ? error.message : 'Lỗi API không xác định'));
        } finally {
            if (loadController === controller) {
                await DashboardUi.finishLoading(els.errorsBody.closest('[data-skeleton]'), controller.signal);
                if (loadController === controller) {
                    loadController = null;
                    setLoading(false);
                    if (state.overview) renderErrors(state.overview.errorPage);
                }
            }
        }
    }

    window.addEventListener('eduhub:view-change', function (event) {
        hideTrendTooltip();
        if (event.detail.view === 'usage') {
            if (event.detail.logMode) state.logMode = event.detail.logMode;
            setPresetRange();
            loadOverview(readFilters(), 0);
        } else {
            cancelLoading();
        }
    });

    els.dashboard.addEventListener('scroll', hideTrendTooltip, { passive: true });
    els.dashboard.addEventListener('pointerdown', function (event) {
        if (!event.target.closest('.usage-point-target')) hideTrendTooltip();
    });
    window.addEventListener('resize', hideTrendTooltip);
    els.preset.addEventListener('change', function () {
        setPresetRange();
        loadOverview(readFilters(), 0);
    });
    els.form.addEventListener('submit', function (event) {
        event.preventDefault();
        loadOverview(readFilters(), 0);
    });
    [els.userId, els.model, els.feature, els.source, els.status].forEach(function (control) {
        control.addEventListener('change', function () {
            loadOverview(readFilters(), 0);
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
