export const PASSWORD_REQUIREMENTS = [
  {
    id: 'minLength',
    label: 'At least 8 characters',
    test: (pw) => pw.length >= 8
  },
  {
    id: 'uppercase',
    label: 'One uppercase letter (A–Z)',
    test: (pw) => /[A-Z]/.test(pw)
  },
  {
    id: 'lowercase',
    label: 'One lowercase letter (a–z)',
    test: (pw) => /[a-z]/.test(pw)
  },
  {
    id: 'number',
    label: 'One number (0–9)',
    test: (pw) => /[0-9]/.test(pw)
  }
];

export const OPTIONAL_SPECIAL_NOTE = 'Special characters are optional';

export function evaluatePasswordPolicy(password = '') {
  const value = typeof password === 'string' ? password : '';
  const results = PASSWORD_REQUIREMENTS.map((req) => ({
    id: req.id,
    label: req.label,
    met: req.test(value)
  }));
  const isValid = results.every((r) => r.met);
  return { isValid, results };
}

export function getPasswordValidationError(password = '') {
  const { isValid, results } = evaluatePasswordPolicy(password);
  if (isValid) return null;
  const missing = results.filter((r) => !r.met).map((r) => r.label.toLowerCase());
  return `Password must include: ${missing.join(', ')}.`;
}
