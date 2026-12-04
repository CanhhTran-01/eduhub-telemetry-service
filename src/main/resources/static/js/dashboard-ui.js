(function (global) {
    'use strict';

    const compactFormatter = new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 });
    const MIN_LOADING_MS = 650;
    const REVEAL_MS = 220;
    const loadingStates = new WeakMap();

    function formatCompact(value) {
        return compactFormatter.formatToParts(value).map(function (part) {
            return part.type === 'compact' && part.value === 'N' ? 'K' : part.value;
        }).join('');
    }

    function setEmptyState(content, empty) {
        const elements = Array.isArray(content) ? content : [content];
        const card = elements[0].closest('.ref-card');
        elements.forEach(function (element) { element.hidden = empty; });
        card.classList.toggle('has-no-data', empty);
        let message = card.querySelector(':scope > .dashboard-empty-state');
        if (!message && empty) {
            message = document.createElement('p');
            message.className = 'dashboard-empty-state';
            message.textContent = 'Chưa có dữ liệu.';
            card.appendChild(message);
        }
        if (message) message.hidden = !empty;
    }

    function skeletonBlock(className, width) {
        return '<span class="skeleton-block ' + (className || '') + '"' +
            (width ? ' style="width:' + width + '%"' : '') + '></span>';
    }

    function skeletonLayout(type, rows) {
        if (type === 'kpi') {
            return skeletonBlock('skeleton-value', 46) + skeletonBlock('skeleton-note', 76);
        }
        if (type === 'chart') {
            return '<div class="skeleton-chart-grid"></div><div class="skeleton-chart-bars">' +
                [34, 58, 44, 76, 55, 90, 68].map(function (height) {
                    return '<span class="skeleton-block skeleton-chart-bar" style="height:' + height + '%"></span>';
                }).join('') + '</div><div class="skeleton-chart-labels">' +
                Array.from({ length: 7 }, function () { return skeletonBlock('', 7); }).join('') + '</div>';
        }
        if (type === 'table') {
            return Array.from({ length: (Number(rows) || 5) + 1 }, function (_, row) {
                return '<div class="skeleton-table-row">' + Array.from({ length: 8 }, function (_, column) {
                    return skeletonBlock('', [72, 55, 84, 62, 78][(row + column) % 5]);
                }).join('') + '</div>';
            }).join('');
        }
        return [88, 72, 60, 48, 35].map(function (width, index) {
            return '<div class="skeleton-ranking-row">' + skeletonBlock('', 68 + index % 2 * 20) +
                skeletonBlock('skeleton-ranking-bar', width) + skeletonBlock('', 70) + '</div>';
        }).join('');
    }

    function setLoading(scope, loading) {
        if (loading) loadingStates.set(scope, { startedAt: performance.now() });
        else loadingStates.delete(scope);
        scope.setAttribute('aria-busy', String(loading));
        const cards = scope.matches('[data-skeleton]') ? [scope] : scope.querySelectorAll('[data-skeleton]');
        cards.forEach(function (card) {
            let skeleton = card.querySelector(':scope > .dashboard-skeleton');
            if (!skeleton && loading) {
                skeleton = document.createElement('div');
                skeleton.className = 'dashboard-skeleton dashboard-skeleton-' + card.dataset.skeleton;
                skeleton.setAttribute('aria-hidden', 'true');
                skeleton.innerHTML = skeletonLayout(card.dataset.skeleton, card.dataset.skeletonRows);
                card.appendChild(skeleton);
            }
            if (!loading) loadingStates.delete(card);
            card.classList.remove('is-revealing');
            card.classList.toggle('is-loading', loading);
            card.setAttribute('aria-busy', String(loading));
            if (skeleton) skeleton.hidden = !loading;
        });
    }

    function waitForLoading(duration, signal) {
        if (signal.aborted) return Promise.resolve(false);
        return new Promise(function (resolve) {
            const timer = setTimeout(finish, duration);
            signal.addEventListener('abort', finish, { once: true });
            function finish() {
                clearTimeout(timer);
                signal.removeEventListener('abort', finish);
                resolve(!signal.aborted);
            }
        });
    }

    async function finishLoading(scope, signal) {
        const state = loadingStates.get(scope);
        if (!state) return;
        // Keep fast responses from flashing the skeleton; navigation can still cancel immediately.
        const remaining = Math.max(0, MIN_LOADING_MS - (performance.now() - state.startedAt));
        if (!await waitForLoading(remaining, signal) || loadingStates.get(scope) !== state) return;
        const cards = scope.matches('[data-skeleton]') ? [scope] : scope.querySelectorAll('[data-skeleton]');
        cards.forEach(function (card) { card.classList.add('is-revealing'); });
        const reducedMotion = global.matchMedia('(prefers-reduced-motion: reduce)').matches;
        await waitForLoading(reducedMotion ? 0 : REVEAL_MS, signal);
    }

    global.DashboardUi = {
        formatCompact: formatCompact, setEmptyState: setEmptyState,
        setLoading: setLoading, finishLoading: finishLoading
    };
})(window);
