import React from 'react';

/**
 * Reusable form field label that enforces consistent Required (*) and Optional badges
 * across the KSIT Campus Venue Booking System.
 */
export default function FormFieldLabel({
  htmlFor,
  children,
  required = false,
  optional = false,
  className = 'form-label',
  style = {}
}) {
  return (
    <label htmlFor={htmlFor} className={className} style={style}>
      <span className="form-label-text">{children}</span>
      {required && (
        <span className="form-required-star" aria-hidden="true">
          *
        </span>
      )}
      {!required && optional && (
        <span className="form-optional-badge">Optional</span>
      )}
    </label>
  );
}
