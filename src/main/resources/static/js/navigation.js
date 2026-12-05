(function () {
    'use strict';

    const views = {
        home: { page: document.getElementById('home-dashboard'), nav: document.getElementById('home-nav-item') },
        usage: { page: document.getElementById('ai-usage-dashboard'), nav: document.getElementById('usage-nav-item') },
        events: { page: document.getElementById('events-dashboard'), nav: document.getElementById('events-nav-item') },
        chat: { page: document.getElementById('chat-shell'), nav: document.getElementById('chat-nav-item') }
    };

    function activateView(view, options) {
        document.body.classList.toggle('is-dashboard', view !== 'chat');
        Object.keys(views).forEach(function (key) {
            const active = key === view;
            views[key].page.hidden = !active;
            views[key].nav.classList.toggle('is-active', active);
            if (active) views[key].nav.setAttribute('aria-current', 'page');
            else views[key].nav.removeAttribute('aria-current');
        });
        // Every selection starts a fresh load, including a click on the current page.
        window.dispatchEvent(new CustomEvent('eduhub:view-change', {
            detail: Object.assign({}, options, { view: view })
        }));
    }

    Object.keys(views).forEach(function (view) {
        views[view].nav.addEventListener('click', function () { activateView(view); });
    });
    document.querySelectorAll('[data-open-usage]').forEach(function (link) {
        link.addEventListener('click', function (event) {
            event.preventDefault();
            activateView('usage', { logMode: link.hasAttribute('data-err') ? 'errors' : 'all' });
        });
    });

    // Page listeners are registered before this script runs.
    activateView('home');
})();
