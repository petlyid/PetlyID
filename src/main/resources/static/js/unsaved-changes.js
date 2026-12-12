// Warns before leaving a page with a form that has unsaved changes (Febo: "if someone leaves
// while writing in info, a pop up should appear").
//
// A form opts in with the attribute data-unsaved. Fields outside the form that point to it with
// form="..." count too (the colour dots on the edit page). A change that is undone again (typing
// a letter and deleting it) is not a change: the form's values are compared with how they were
// when the page opened.
//
// - Links on the page (back arrow, X, menu, SV | EN) and other forms (the lost switch, remove
//   photo) open our own sheet: the <dialog id="leave-sheet"> from fragments.html.
// - Closing the tab, reloading or the browser's own back button can only get the browser's own
//   question (beforeunload): browsers don't allow our own text or design there.
// - Sending the form itself is never stopped.
//
// window.petlyLeaveGuard.confirm(onLeave, onStay) lets other scripts ask first, e.g. the photo
// upload, which sends its own form from JavaScript (form.submit() skips the submit event).
(function () {
    var forms = Array.prototype.slice.call(document.querySelectorAll('form[data-unsaved]'));
    var sheet = document.getElementById('leave-sheet');
    if (!forms.length) return;

    function snapshot(form) {
        var values = [];
        new FormData(form).forEach(function (value, name) {
            if (name === '_csrf' || name === 'version') return;
            values.push(name + '=' + (typeof value === 'string' ? value : value.name));
        });
        return values.join('&');
    }

    var start = forms.map(snapshot);
    var leaving = false; // true once the person has chosen to leave, or a form is being sent

    function hasChanges() {
        if (leaving) return false;
        return forms.some(function (form, i) { return snapshot(form) !== start[i]; });
    }

    // Our own sheet. Without <dialog> support (very old browsers) fall back to the plain confirm().
    function confirmLeave(onLeave, onStay) {
        if (!hasChanges()) { onLeave(); return; }
        if (!sheet || typeof sheet.showModal !== 'function') {
            if (window.confirm(sheet ? sheet.querySelector('h2').textContent : '')) { leaving = true; onLeave(); }
            else if (onStay) onStay();
            return;
        }
        sheet.returnValue = '';
        sheet.onclose = function () {
            if (sheet.returnValue === 'leave') { leaving = true; onLeave(); }
            else if (onStay) onStay();
        };
        sheet.showModal();
        sheet.querySelector('[value=stay]').focus();
    }
    window.petlyLeaveGuard = { confirm: confirmLeave, hasChanges: hasChanges };

    if (sheet) {
        // Tapping the dimmed background means "stay", like Esc
        sheet.addEventListener('click', function (e) { if (e.target === sheet) sheet.close('stay'); });
    }

    // Links: open the sheet instead of following the link
    document.addEventListener('click', function (e) {
        if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
        var link = e.target.closest('a[href]');
        if (!link || link.target === '_blank' || link.hasAttribute('download')) return;
        var href = link.getAttribute('href');
        if (href.charAt(0) === '#' || /^(mailto|tel):/i.test(href)) return;
        if (!hasChanges()) return;
        e.preventDefault();
        confirmLeave(function () { location.href = link.href; });
    });

    // Forms: sending the guarded form is fine; any other form (lost switch, remove photo) asks first
    document.addEventListener('submit', function (e) {
        var form = e.target;
        if (form.method === 'dialog') return; // the sheet's own buttons
        if (forms.indexOf(form) !== -1) { leaving = true; return; }
        if (e.defaultPrevented || !hasChanges()) return;
        e.preventDefault();
        var submitter = e.submitter;
        confirmLeave(function () {
            if (form.requestSubmit) form.requestSubmit(submitter && submitter.form === form ? submitter : undefined);
            else form.submit();
        });
    });

    // Closing the tab, reloading, typing a new address: only the browser's own question is allowed
    window.addEventListener('beforeunload', function (e) {
        if (!hasChanges()) return;
        e.preventDefault();
        e.returnValue = ''; // older browsers need this to show the question
    });

    // Back from the next page (bfcache): start counting changes again
    window.addEventListener('pageshow', function (e) {
        if (e.persisted) { leaving = false; start = forms.map(snapshot); }
    });
})();
