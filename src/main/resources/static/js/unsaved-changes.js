// Warns before leaving a page with a form that has unsaved changes (Febo: "if someone leaves
// while writing in info, a pop up should appear").
//
// A form opts in with the attribute data-unsaved. Fields outside the form that point to it with
// form="..." count too (the colour dots on the edit page). A change that is undone again (typing
// a letter and deleting it) is not a change: the form's values are compared with how they were
// when the page opened.
//
// - Links on the page (back arrow, X, menu, SV | EN) open our own sheet: the
//   <dialog id="leave-sheet"> from fragments.html.
// - The page's other forms (the photo, remove photo, the lost switch) come back to this same
//   page, so they don't ask: the unsaved values are kept in sessionStorage and filled in again
//   when the page comes back (Febo: adding a photo after picking a colour must not ask).
// - Closing the tab, reloading or the browser's own back button can only get the browser's own
//   question (beforeunload): browsers don't allow our own text or design there.
// - Sending the form itself is never stopped.
//
// window.petlyLeaveGuard.keepForReload() is for scripts that send one of those forms themselves
// (the photo upload uses form.submit(), which skips the submit event).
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

    // ---- Keeping unsaved values while another form on the page reloads it ----
    var draftKey = 'petly-unsaved:' + location.pathname;
    var DRAFT_MINUTES = 15;

    function fields(form) { // the form's own fields and those outside it with form="..."
        return Array.prototype.filter.call(form.elements, function (el) {
            return el.name && el.name !== '_csrf' && el.name !== 'version' && el.type !== 'file'
                && el.type !== 'submit' && el.type !== 'button' && el.type !== 'hidden';
        });
    }

    function keepForReload() {
        if (!hasChanges()) return;
        var draft = forms.map(function (form) {
            return fields(form).map(function (el) {
                return (el.type === 'radio' || el.type === 'checkbox') ? [el.name, el.value, el.checked] : [el.name, el.value];
            });
        });
        try { sessionStorage.setItem(draftKey, JSON.stringify({ at: Date.now(), forms: draft })); } catch (e) { /* private mode */ }
        leaving = true;
    }

    function restoreDraft() {
        var draft;
        try {
            draft = JSON.parse(sessionStorage.getItem(draftKey));
            sessionStorage.removeItem(draftKey);
        } catch (e) { return; }
        if (!draft || Date.now() - draft.at > DRAFT_MINUTES * 60000) return;
        forms.forEach(function (form, i) {
            var saved = draft.forms[i] || [];
            fields(form).forEach(function (el, j) {
                var item = saved[j];
                if (!item || item[0] !== el.name) return; // the page changed: leave the field alone
                if (el.type === 'radio' || el.type === 'checkbox') {
                    if (el.checked === item[2]) return;
                    el.checked = item[2];
                    if (el.checked) el.dispatchEvent(new Event('change', { bubbles: true }));
                } else if (el.value !== item[1]) {
                    el.value = item[1];
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                }
            });
        });
    }
    restoreDraft(); // still unsaved: the start values stay what the server sent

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
    window.petlyLeaveGuard = { confirm: confirmLeave, hasChanges: hasChanges, keepForReload: keepForReload };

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
        confirmLeave(function () { // the back arrow goes back (js/back-arrow.js), other links to their href
            if (link.hasAttribute('data-back') && window.petlyGoBack) window.petlyGoBack(link); else location.href = link.href;
        });
    });

    // Forms: sending the guarded form is fine. The page's other forms come back to this page,
    // so keep the unsaved values for when it does.
    document.addEventListener('submit', function (e) {
        var form = e.target;
        if (form.method === 'dialog' || e.defaultPrevented) return; // the sheet's own buttons
        if (forms.indexOf(form) !== -1) {
            leaving = true;
            try { sessionStorage.removeItem(draftKey); } catch (err) { /* private mode */ }
            return;
        }
        keepForReload();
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
