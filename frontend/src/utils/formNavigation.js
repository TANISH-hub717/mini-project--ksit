import { useCallback, useRef, useState } from 'react';

const FOCUSABLE_FIELD_SELECTOR = [
  'input:not([type="hidden"]):not([disabled]):not([data-skip-enter-nav="true"])',
  'select:not([disabled]):not([data-skip-enter-nav="true"])',
  'textarea:not([disabled]):not([data-skip-enter-nav="true"])',
  'button[data-udp-trigger="true"]:not([disabled])',
  'button[data-tsp-trigger="true"]:not([disabled])',
  '[data-form-focusable="true"]:not([disabled])'
].join(', ');

function isVisibleElement(el) {
  if (!el) return false;
  const style = window.getComputedStyle(el);
  if (style.display === 'none' || style.visibility === 'hidden') return false;
  return el.offsetParent !== null || style.position === 'fixed';
}

export function getFocusableFormFields(formElement) {
  if (!formElement) return [];
  return Array.from(formElement.querySelectorAll(FOCUSABLE_FIELD_SELECTOR)).filter(
    (el) => isVisibleElement(el) && !el.closest('[data-skip-enter-nav-group="true"]')
  );
}

export function getFieldIdentifier(el) {
  if (!el) return '';
  return el.getAttribute('name') || el.getAttribute('id') || '';
}

export function validateFieldElement(el) {
  if (!el) return { valid: true, message: '' };

  // Custom date picker trigger button
  if (el.getAttribute('data-udp-trigger') === 'true') {
    const isReq = el.getAttribute('data-required') === 'true';
    const wrapper = el.closest('[data-value]');
    const val = wrapper ? wrapper.getAttribute('data-value') : '';
    if (isReq && (!val || !val.trim())) {
      return { valid: false, message: 'Please select a date.' };
    }
    return { valid: true, message: '' };
  }

  // Native inputs, selects, textareas
  if (typeof el.checkValidity === 'function') {
    if (el.required && typeof el.value === 'string' && !el.value.trim()) {
      return { valid: false, message: 'This field is required.' };
    }
    if (!el.checkValidity()) {
      return {
        valid: false,
        message: el.validationMessage || 'Please enter a valid value.'
      };
    }
  }

  return { valid: true, message: '' };
}

export function focusFirstInvalidField(formElement) {
  if (!formElement) return null;
  const fields = getFocusableFormFields(formElement);
  for (const field of fields) {
    const isAriaInvalid = field.getAttribute('aria-invalid') === 'true';
    const { valid } = validateFieldElement(field);
    if (isAriaInvalid || !valid) {
      field.focus();
      if (typeof field.scrollIntoView === 'function') {
        field.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
      return field;
    }
  }
  return null;
}

/**
 * Handles Enter-to-Next keyboard navigation inside a <form>.
 * Preserves native Enter behaviour inside textareas, selects, buttons,
 * open dropdown/date/time popovers, and explicit submit triggers.
 */
export function handleFormEnterKeyDown(event, options = {}) {
  if (event.key !== 'Enter') return;
  if (event.ctrlKey || event.metaKey || event.altKey || event.shiftKey) return;

  const target = event.target;
  if (!target) return;

  const tag = target.tagName;
  // Preserve native Enter behaviour for textarea newlines, select options, and buttons
  if (tag === 'TEXTAREA' || tag === 'SELECT' || tag === 'BUTTON') return;

  // Preserve Enter inside open popovers, dialogs, or listboxes (date/time pickers)
  if (
    target.closest('.udp-popover') ||
    target.closest('.time-picker-dropdown') ||
    target.closest('[role="listbox"]')
  ) {
    return;
  }

  // Allow opt-in submit on a specific input (e.g., final field of a 2-field login form)
  if (target.getAttribute('data-enter-submit') === 'true') return;

  if (tag !== 'INPUT') return;

  const type = (target.getAttribute('type') || 'text').toLowerCase();
  if (type === 'submit' || type === 'button' || type === 'reset' || type === 'checkbox' || type === 'radio') {
    return;
  }

  const form = options.formElement || target.closest('form');
  if (!form) return;

  // Prevent accidental premature form submission
  event.preventDefault();

  const { valid, message } = validateFieldElement(target);
  const customValidator = options.validateField ? options.validateField(target) : null;
  const effectiveValid = customValidator ? customValidator.valid : valid;
  const effectiveMessage = customValidator ? customValidator.message : message;

  if (!effectiveValid) {
    target.setAttribute('aria-invalid', 'true');
    if (options.onFieldError) {
      options.onFieldError(target, effectiveMessage);
    } else if (typeof target.reportValidity === 'function') {
      target.reportValidity();
    }
    target.focus();
    return;
  }

  target.removeAttribute('aria-invalid');
  if (options.onFieldClear) {
    options.onFieldClear(target);
  }

  const fields = getFocusableFormFields(form);
  const idx = fields.indexOf(target);
  if (idx >= 0 && idx < fields.length - 1) {
    fields[idx + 1].focus();
    return;
  }

  // Last field reached: focus the primary submit button for review/confirmation
  const submitBtn = form.querySelector('button[type="submit"]:not([disabled])');
  if (submitBtn && isVisibleElement(submitBtn)) {
    submitBtn.focus();
  }
}

export function useFormEnterNavigation(options = {}) {
  const formRef = useRef(null);
  const [fieldErrors, setFieldErrors] = useState({});

  const clearFieldError = useCallback((fieldKey) => {
    if (!fieldKey) return;
    setFieldErrors((prev) => {
      if (!prev[fieldKey]) return prev;
      const next = { ...prev };
      delete next[fieldKey];
      return next;
    });
  }, []);

  const setFieldError = useCallback((fieldKey, message) => {
    if (!fieldKey) return;
    setFieldErrors((prev) => ({ ...prev, [fieldKey]: message }));
  }, []);

  const handleKeyDown = useCallback(
    (event) => {
      handleFormEnterKeyDown(event, {
        formElement: formRef.current,
        validateField: options.validateField,
        onFieldError: (el, msg) => {
          const key = getFieldIdentifier(el);
          if (key) {
            setFieldError(key, msg);
          } else if (typeof el.reportValidity === 'function') {
            el.reportValidity();
          }
        },
        onFieldClear: (el) => {
          const key = getFieldIdentifier(el);
          if (key) clearFieldError(key);
        }
      });
    },
    [clearFieldError, options.validateField, setFieldError]
  );

  const focusFirstInvalid = useCallback(() => {
    return focusFirstInvalidField(formRef.current);
  }, []);

  return {
    formRef,
    fieldErrors,
    setFieldErrors,
    setFieldError,
    clearFieldError,
    handleKeyDown,
    focusFirstInvalid
  };
}
