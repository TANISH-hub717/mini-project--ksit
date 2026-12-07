import React, { useState, useRef, useEffect, useId } from 'react';
import { Info } from 'lucide-react';
import { PASSWORD_REQUIREMENTS, OPTIONAL_SPECIAL_NOTE } from '../utils/passwordPolicy';

export default function PasswordInfoButton() {
  const [open, setOpen] = useState(false);
  const wrapperRef = useRef(null);
  const popoverId = useId();

  useEffect(() => {
    if (!open) return;

    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };

    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        setOpen(false);
      }
    };

    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('touchstart', handleOutside);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('touchstart', handleOutside);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  return (
    <span className="password-info-wrapper" ref={wrapperRef}>
      <button
        type="button"
        className="password-info-btn"
        onClick={() => setOpen((prev) => !prev)}
        aria-label="Password requirements"
        aria-expanded={open}
        aria-controls={popoverId}
        title="Password requirements"
      >
        <Info size={14} />
      </button>

      {open && (
        <div
          id={popoverId}
          role="dialog"
          aria-label="Password requirements"
          className="password-info-popover"
        >
          <div className="password-info-title">Password requirements</div>
          <ul className="password-info-list">
            {PASSWORD_REQUIREMENTS.map((req) => (
              <li key={req.id}>{req.label}.</li>
            ))}
            <li>{OPTIONAL_SPECIAL_NOTE}.</li>
          </ul>
        </div>
      )}
    </span>
  );
}
