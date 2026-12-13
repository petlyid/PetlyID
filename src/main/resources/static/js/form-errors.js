// Our own error messages instead of the browser's bubble ("Please match the requested format.").
//
// The browser still checks required, pattern, minlength, type="email" and so on before a form
// is sent, but instead of its own bubble (in the browser's language, with its own look) the
// message is written under the field in red, like the errors the server sends back.
// The texts come from <meta name="form-errors"> in fragments.html (Swedish or English).
// A field can have its own text:
//   data-required="..."  when it is left empty (e.g. "Fyll i djurets namn")
//   title="..."          when it does not match its pattern (e.g. the phone number example)
// Without JavaScript the browser's bubble is shown, and the server checks everything anyway.
(function () {
    var meta = document.querySelector('meta[name=form-errors]');
    if (!meta) return;
    var text = meta.dataset;
    var focusedThisRound = false;

    function messageFor(field) {
        var v = field.validity;
        if (v.valueMissing) {
            return field.dataset.required
                || (field.type === 'radio' || field.tagName === 'SELECT' ? text.choose : text.required);
        }
        if (v.typeMismatch && field.type === 'email') return text.email;
        if (v.patternMismatch) return field.title || text.format;
        if (v.tooShort) return text.tooShort.replace('{0}', field.minLength);
        if (v.tooLong) return text.tooLong.replace('{0}', field.maxLength);
        if (v.rangeUnderflow || v.rangeOverflow) return text.range.replace('{0}', field.min).replace('{1}', field.max);
        return field.title || text.format;
    }

    // Where the message goes: in the field's row (where the server's errors are), under the
    // password field with its eye button, or under the animal tiles.
    function boxFor(field) {
        if (field.type === 'radio') return field.closest('fieldset') || field.parentNode;
        return field.closest('label.row-main') || field.closest('label') || field.parentNode;
    }

    function errorFor(field, create) {
        var box = boxFor(field);
        var error = box.querySelector('.field-error[data-for="' + field.name + '"]')
            || box.querySelector(':scope > .field-error');
        if (!error && create) {
            error = document.createElement('span');
            error.className = 'field-error';
            var anchor = field.type === 'radio' ? box.querySelector('.species-tiles') || field.parentNode
                : field.closest('.password-field') || field;
            if (anchor.parentNode === box || box.contains(anchor)) anchor.after(error); else box.append(error);
        }
        if (error) {
            error.dataset.for = field.name;
            if (!error.id) error.id = 'error-' + field.name;
        }
        return error;
    }

    function show(field) {
        var error = errorFor(field, true);
        error.textContent = messageFor(field);
        error.hidden = false;
        field.setAttribute('aria-invalid', 'true');
        field.setAttribute('aria-describedby', error.id);
    }

    function clear(field) {
        var error = errorFor(field, false);
        if (error) error.hidden = true;
        field.removeAttribute('aria-invalid');
        if (error && field.getAttribute('aria-describedby') === error.id) field.removeAttribute('aria-describedby');
    }

    // "invalid" fires once for each wrong field when the form is sent. Stop the bubble, write
    // our message, and move to the first wrong field (the browser no longer does that itself).
    document.addEventListener('invalid', function (e) {
        var field = e.target;
        e.preventDefault();
        // Every radio button of an unanswered group fires "invalid": show one message, from
        // the group's required radio (which holds the group's own text).
        if (field.type === 'radio' && field.form) {
            field = field.form.querySelector('input[type=radio][name="' + field.name + '"][required]') || field;
        }
        show(field);
        if (!focusedThisRound) {
            focusedThisRound = true;
            field.focus();
            field.scrollIntoView({block: 'center', behavior: 'smooth'});
            setTimeout(function () { focusedThisRound = false; }, 0);
        }
    }, true);

    // The message goes away as soon as the field is right. (validity is read, not
    // checkValidity(), which would fire "invalid" again.)
    function recheck(e) {
        var field = e.target;
        if (!field.willValidate) return;
        if (field.type === 'radio') { // the error sits on the group's required radio
            field = field.form && field.form.querySelector('input[type=radio][name="' + field.name + '"][aria-invalid=true]');
            if (field && field.validity.valid) clear(field);
            return;
        }
        if (field.getAttribute('aria-invalid') !== 'true') return;
        if (field.validity.valid) clear(field);
        else errorFor(field, true).textContent = messageFor(field);
    }
    // QA: letters-only fields said "no numbers" only after Nästa was pressed. Now a character the
    // field doesn't take is pointed out at once, while typing. Only characters that can never be
    // right are flagged here; a phone number that is still too short waits until the form is sent.
    function wrongWhileTyping(field) {
        if (!field.value || !field.pattern) return false;
        if (field.type === 'tel') {
            return /[^0-9 ()\-]/.test(field.value);
        }
        return field.validity.patternMismatch; // names, breed, address: [...]* patterns
    }

    function checkWhileTyping(e) {
        var field = e.target;
        if (field.getAttribute('aria-invalid') === 'true' || !field.willValidate) return;
        if (wrongWhileTyping(field)) show(field);
    }

    // Phone numbers take at most 10 digits (Febo): an 11th digit is not typed at all, the same way
    // maxlength stops other fields. Spaces and dashes don't count.
    function stopAtTenDigits(e) {
        var field = e.target;
        if (field.type !== 'tel') return;
        var digits = 0, kept = '';
        for (var i = 0; i < field.value.length; i++) {
            var c = field.value.charAt(i);
            if (c >= '0' && c <= '9') { if (digits === 10) continue; digits++; }
            kept += c;
        }
        if (kept !== field.value) {
            var at = field.selectionStart - (field.value.length - kept.length);
            field.value = kept;
            try { field.setSelectionRange(at, at); } catch (err) { /* not every input allows it */ }
        }
    }

    // Febo: fields with the same data-together="..." (the home address: street, postcode, town)
    // are optional, but all or none. As soon as one is filled in the others become required,
    // and when the owner leaves the group with one still empty, it turns red at once.
    function together(field) {
        var name = field.dataset && field.dataset.together;
        if (!name || !field.form) return [];
        return Array.prototype.slice.call(field.form.querySelectorAll('[data-together="' + name + '"]'));
    }

    function updateTogether(e) {
        var group = together(e.target);
        if (!group.length) return;
        var any = group.some(function (f) { return f.value.trim() !== ''; });
        group.forEach(function (f) {
            f.required = any;
            if (!any && f.validity.valid) clear(f);
        });
    }

    function leaveTogether(e) {
        var group = together(e.target);
        if (!group.length || group.indexOf(e.relatedTarget) !== -1) return; // still in the group
        if (!group.some(function (f) { return f.value.trim() !== ''; })) return;
        group.forEach(function (f) { if (!f.validity.valid) show(f); });
    }

    document.querySelectorAll('[data-together]').forEach(function (f) { updateTogether({target: f}); });
    document.addEventListener('input', updateTogether, true);
    document.addEventListener('focusout', leaveTogether, true);

    document.addEventListener('input', stopAtTenDigits, true);
    document.addEventListener('input', recheck, true);
    document.addEventListener('input', checkWhileTyping, true);
    document.addEventListener('change', recheck, true);
})();
