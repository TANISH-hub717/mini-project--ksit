import React from 'react';
import { CheckCircle2, Circle } from 'lucide-react';
import {
  evaluatePasswordPolicy,
  getPasswordValidationError,
  OPTIONAL_SPECIAL_NOTE
} from '../utils/passwordPolicy';

export default function PasswordRequirementsChecklist({ password = '' }) {
  if (!password) return null;

  const { isValid, results } = evaluatePasswordPolicy(password);
  const validationError = !isValid ? getPasswordValidationError(password) : null;

  return (
    <div className="password-checklist" aria-live="polite">
      <ul className="password-checklist-list">
        {results.map((item) => (
          <li
            key={item.id}
            className={`password-checklist-item ${item.met ? 'met' : 'unmet'}`}
          >
            {item.met ? <CheckCircle2 size={13} /> : <Circle size={13} />}
            <span>{item.label}</span>
          </li>
        ))}
        <li className="password-checklist-item optional">
          <Circle size={13} />
          <span>{OPTIONAL_SPECIAL_NOTE}</span>
        </li>
      </ul>
      {validationError && (
        <p className="password-validation-msg" role="alert">
          {validationError}
        </p>
      )}
    </div>
  );
}
