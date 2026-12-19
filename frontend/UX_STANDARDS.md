# KSIT Campus Venue Booking System — Global Form UX Standard

This document defines the **permanent Global Form UX Standard** for all existing and future forms in `frontend/`.

Every new form, modal, filter bar, or multi-step workflow must follow this standard before it is considered complete.

---

## 1. Core Principles

1. **Enter-to-Next Navigation:** Pressing `Enter` inside a single-line input validates that field and moves focus to the next logical enabled field — never accidentally submitting a form mid-way.
2. **Consistent Field Indicators:**
   - **Required** fields display a red asterisk (`*`) via `FormFieldLabel` (`required`).
   - **Optional** fields display an `Optional` badge via `FormFieldLabel` (`optional`).
   - Never rely on placeholder text alone to indicate whether a field is required or optional.
3. **Preserve Native Keyboard Behaviour:**
   - `Enter` inside `<textarea>` inserts a newline.
   - `Enter` inside `<select>` selects the highlighted option.
   - `Enter` inside `UnifiedDatePicker` / `TimeSlotPicker` popovers confirms the selection.
   - `Escape` closes open popovers, dropdowns, and modal dialogs.
   - `Tab` / `Shift + Tab` move cleanly between interactive controls.
4. **Error Focus & Value Preservation:**
   - Validation errors appear close to the relevant field.
   - Submitting an invalid form (including custom `onSubmit` validation branches before API submission) must call `focusFirstInvalid()` so the first invalid required field is focused automatically.
   - Previously entered values are always preserved when validation fails.
5. **Nested Modal `Escape` Handling:**
   - When a parent modal renders a child `ConfirmationDialog` or nested popup, the parent modal's `Escape` listener **must** guard against closing while the child dialog is open (for example, `if (e.key === 'Escape' && !confirmOpen)`), so only the topmost active dialog closes.

---

## 2. Shared Utilities & Components

### A. `useFormEnterNavigation` (`src/utils/formNavigation.js`)

Use this hook on `<form>` elements:

```jsx
import { useFormEnterNavigation } from '../utils/formNavigation';

const {
  formRef,
  fieldErrors,
  clearFieldError,
  handleKeyDown,
  focusFirstInvalid
} = useFormEnterNavigation();

<form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit}>
  ...
</form>
```

- **How it works:**
  - `handleKeyDown` intercepts `Enter` on single-line `<input>` elements, validates the current field (`validateFieldElement`), keeps focus on invalid required fields, skips internal helper buttons marked `data-skip-enter-nav="true"` (such as password visibility toggles), and advances to the next logical enabled field.
  - When the final field is reached, focus moves to the primary `button[type="submit"]` so the user can review and confirm.
  - Never attach a global `window` `keydown` handler that interferes with modals, dropdowns, date pickers, or textareas.

### B. `FormFieldLabel` (`src/components/FormFieldLabel.jsx`)

```jsx
import FormFieldLabel from '../components/FormFieldLabel';

<FormFieldLabel htmlFor="venue-name" required>
  Venue Name
</FormFieldLabel>

<FormFieldLabel htmlFor="staff-id" optional>
  Staff / Faculty ID
</FormFieldLabel>
```

### C. Date & Time Pickers
- Always use `UnifiedDatePicker` (`src/components/UnifiedDatePicker.jsx`) instead of native `<input type="date">`.
- Always use `TimeSlotPicker` (`src/components/TimeSlotPicker.jsx`) instead of native `<input type="time">`.
- Pass `required` when mandatory so `formNavigation.js` can validate and focus the trigger if empty.

---

## 3. Definition of Done for New Forms

A new form is complete only when:
- [ ] `<form ref={formRef} onKeyDown={handleKeyDown}>` is wired using `useFormEnterNavigation`.
- [ ] Every field uses `FormFieldLabel` with `required` or `optional` (matching backend rules).
- [ ] Optional fields can be skipped with `Enter` or mouse without validation errors.
- [ ] Required fields block progression on `Enter` and show an inline error near the field.
- [ ] `<textarea>` inserts newlines on `Enter`, and open dialogs/popovers close on `Escape`.
- [ ] `npm run lint` (0 errors) and `npm run build` pass.
