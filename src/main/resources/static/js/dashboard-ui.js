(function (global) {
    'use strict';

    const compactFormatter = new Intl.NumberFormat('vi-VN', { notation: 'compact', maximumFractionDigits: 1 });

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

    global.DashboardUi = { formatCompact: formatCompact, setEmptyState: setEmptyState };
})(window);
