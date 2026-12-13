// The back arrow at the top of a page (fragments :: backArrow) goes back to the page you came
// from, like the browser's back button. Its href is the page to go to when there is no such
// page on Petly ID: the link was opened directly (from a mail, a bookmark) or from another site.
// On a page with unsaved changes, unsaved-changes.js asks first and then calls petlyGoBack.
(function () {
    function cameFromHere() {
        if (!document.referrer || history.length < 2) return false;
        try {
            var from = new URL(document.referrer);
            return from.origin === location.origin && from.href !== location.href;
        } catch (e) { return false; }
    }

    // Goes back if the previous page is ours, otherwise to the link's href.
    window.petlyGoBack = function (link) {
        if (cameFromHere()) history.back(); else location.href = link.href;
    };

    document.addEventListener('click', function (e) {
        var link = e.target.closest('a[data-back]');
        if (!link || e.defaultPrevented || e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
        e.preventDefault();
        window.petlyGoBack(link);
    });
})();
