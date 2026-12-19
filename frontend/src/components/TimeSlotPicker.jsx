import React, { useState, useRef, useEffect, useMemo } from 'react';
import { Clock, ChevronDown, ChevronUp, AlertCircle } from 'lucide-react';

const STRICT_TIME_REGEX = /^([01]\d|2[0-3]):([0-5]\d)$/;
const PADDABLE_TIME_REGEX = /^([01]?\d|2[0-3]):([0-5]\d)$/;
const INVALID_TIME_MSG = 'Enter a valid 24-hour time in HH:mm format (hours 00–23, minutes 00–59).';

const TIME_SLOTS_24H = (() => {
  const slots = [];
  for (let h = 0; h < 24; h++) {
    for (const m of [0, 15, 30, 45]) {
      slots.push(`${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`);
    }
  }
  return slots;
})();

function parseValidParts(timeStr) {
  if (!timeStr) return null;
  const match = PADDABLE_TIME_REGEX.exec(timeStr.trim());
  if (!match) return null;
  return {
    hour: Number(match[1]),
    minute: Number(match[2])
  };
}

function formatParts(hour, minute) {
  const safeH = ((hour % 24) + 24) % 24;
  const safeM = ((minute % 60) + 60) % 60;
  return `${String(safeH).padStart(2, '0')}:${String(safeM).padStart(2, '0')}`;
}

export default function TimeSlotPicker({
  id,
  value = '',
  onChange,
  placeholder = 'HH:mm (24h)',
  required = false,
  disabled = false,
  minTime = null
}) {
  const [open, setOpen] = useState(false);
  const [inputValue, setInputValue] = useState(value || '');
  const [validationError, setValidationError] = useState('');
  const wrapperRef = useRef(null);
  const listRef = useRef(null);
  const inputRef = useRef(null);

  useEffect(() => {
    setInputValue(value || '');
    if (value && STRICT_TIME_REGEX.test(value)) {
      setValidationError('');
      inputRef.current?.setCustomValidity?.('');
    }
  }, [value]);

  useEffect(() => {
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, []);

  const availableSlots = useMemo(() => {
    if (!minTime || !STRICT_TIME_REGEX.test(minTime)) return TIME_SLOTS_24H;
    return TIME_SLOTS_24H.filter((slot) => slot > minTime);
  }, [minTime]);

  useEffect(() => {
    if (open && listRef.current) {
      const target = listRef.current.querySelector('.time-slot-option.selected')
        || listRef.current.querySelector('[data-slot="09:00"]')
        || listRef.current.querySelector('.time-slot-option');
      if (target) {
        target.scrollIntoView({ block: 'nearest' });
      }
    }
  }, [open]);

  const currentParts = useMemo(() => {
    const parsed = parseValidParts(inputValue) || parseValidParts(value);
    if (parsed) return parsed;
    if (minTime && STRICT_TIME_REGEX.test(minTime)) {
      const [mh, mm] = minTime.split(':').map(Number);
      const total = Math.min(23 * 60 + 59, mh * 60 + mm + 30);
      return { hour: Math.floor(total / 60), minute: total % 60 };
    }
    return { hour: 9, minute: 0 };
  }, [inputValue, value, minTime]);

  const commitValid = (formatted) => {
    setInputValue(formatted);
    setValidationError('');
    inputRef.current?.setCustomValidity?.('');
    onChange(formatted);
  };

  const handleInputChange = (e) => {
    const raw = e.target.value;
    setInputValue(raw);
    setValidationError('');
    inputRef.current?.setCustomValidity?.('');

    if (raw === '') {
      onChange('');
      return;
    }

    if (STRICT_TIME_REGEX.test(raw)) {
      onChange(raw);
    } else if (value) {
      // Prevent stale previously-selected time from persisting while user is typing invalid/partial text
      onChange('');
    }
  };

  const validateAndNormalize = (rawText) => {
    const trimmed = (rawText || '').trim();
    if (!trimmed) {
      setInputValue('');
      setValidationError('');
      inputRef.current?.setCustomValidity?.('');
      onChange('');
      return true;
    }

    const match = PADDABLE_TIME_REGEX.exec(trimmed);
    if (match) {
      const normalized = `${String(Number(match[1])).padStart(2, '0')}:${match[2]}`;
      commitValid(normalized);
      return true;
    }

    setValidationError(INVALID_TIME_MSG);
    inputRef.current?.setCustomValidity?.(INVALID_TIME_MSG);
    onChange('');
    return false;
  };

  const handleBlur = (e) => {
    if (wrapperRef.current && e.relatedTarget && wrapperRef.current.contains(e.relatedTarget)) {
      return;
    }
    setOpen(false);
    validateAndNormalize(inputValue);
  };

  const handleSelect = (slot) => {
    commitValid(slot);
    setOpen(false);
  };

  const stepWheelHour = (delta) => {
    const next = formatParts(currentParts.hour + delta, currentParts.minute);
    commitValid(next);
  };

  const stepWheelMinute = (delta) => {
    const next = formatParts(currentParts.hour, currentParts.minute + delta);
    commitValid(next);
  };

  const handleWheelPartChange = (kind, rawVal) => {
    const digitsOnly = rawVal.replace(/\D/g, '').slice(0, 2);
    if (digitsOnly === '') return;
    const num = Number(digitsOnly);
    if (kind === 'hour' && num >= 0 && num <= 23) {
      commitValid(formatParts(num, currentParts.minute));
    } else if (kind === 'minute' && num >= 0 && num <= 59) {
      commitValid(formatParts(currentParts.hour, num));
    }
  };

  return (
    <div className="time-picker-wrapper" ref={wrapperRef}>
      <div className="time-picker-input-wrap">
        <Clock size={14} className="time-picker-icon" />
        <input
          ref={inputRef}
          id={id}
          type="text"
          inputMode="numeric"
          className={`form-control time-picker-input ${validationError ? 'input-error' : ''}`}
          value={inputValue}
          placeholder={placeholder}
          aria-invalid={Boolean(validationError)}
          onFocus={() => !disabled && setOpen(true)}
          onChange={handleInputChange}
          onBlur={handleBlur}
          onKeyDown={(e) => {
            if (e.key === 'Escape') {
              setOpen(false);
              return;
            }
            if (e.key === 'Tab') {
              setOpen(false);
              return;
            }
            if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
              e.preventDefault();
              if (!open) {
                setOpen(true);
                return;
              }
              if (availableSlots.length === 0) return;
              const currentIndex = availableSlots.indexOf(inputValue);
              const delta = e.key === 'ArrowDown' ? 1 : -1;
              const nextIndex = currentIndex === -1
                ? 0
                : (currentIndex + delta + availableSlots.length) % availableSlots.length;
              commitValid(availableSlots[nextIndex]);
              return;
            }
            if (e.key === 'Enter') {
              const ok = validateAndNormalize(inputValue);
              if (!ok) {
                e.preventDefault();
                e.stopPropagation();
                return;
              }
              if (open) {
                e.preventDefault();
                e.stopPropagation();
                setOpen(false);
              }
            }
          }}
          required={required}
          disabled={disabled}
          autoComplete="off"
        />
        <button
          type="button"
          className="time-picker-toggle"
          onClick={() => !disabled && setOpen((o) => !o)}
          disabled={disabled}
          aria-label="Toggle 24-hour time options"
          tabIndex={-1}
          data-skip-enter-nav="true"
        >
          <ChevronDown size={15} />
        </button>
      </div>

      {validationError && (
        <div className="time-picker-error" role="alert">
          <AlertCircle size={12} />
          <span>{validationError}</span>
        </div>
      )}

      {open && !disabled && (
        <div className="time-picker-dropdown" ref={listRef} role="listbox" aria-label="24-hour time selector">
          <div className="time-wheel-bar">
            <div className="time-wheel-col">
              <span className="time-wheel-caption">Hour (00–23)</span>
              <div className="time-wheel-stepper">
                <button
                  type="button"
                  className="time-wheel-btn"
                  aria-label="Increase hour"
                  onMouseDown={(e) => { e.preventDefault(); stepWheelHour(1); }}
                >
                  <ChevronUp size={13} />
                </button>
                <input
                  type="text"
                  inputMode="numeric"
                  className="time-wheel-num-input"
                  aria-label="Hour"
                  value={String(currentParts.hour).padStart(2, '0')}
                  onChange={(e) => handleWheelPartChange('hour', e.target.value)}
                />
                <button
                  type="button"
                  className="time-wheel-btn"
                  aria-label="Decrease hour"
                  onMouseDown={(e) => { e.preventDefault(); stepWheelHour(-1); }}
                >
                  <ChevronDown size={13} />
                </button>
              </div>
            </div>

            <span className="time-wheel-colon">:</span>

            <div className="time-wheel-col">
              <span className="time-wheel-caption">Min (00–59)</span>
              <div className="time-wheel-stepper">
                <button
                  type="button"
                  className="time-wheel-btn"
                  aria-label="Increase minute"
                  onMouseDown={(e) => { e.preventDefault(); stepWheelMinute(1); }}
                >
                  <ChevronUp size={13} />
                </button>
                <input
                  type="text"
                  inputMode="numeric"
                  className="time-wheel-num-input"
                  aria-label="Minute"
                  value={String(currentParts.minute).padStart(2, '0')}
                  onChange={(e) => handleWheelPartChange('minute', e.target.value)}
                />
                <button
                  type="button"
                  className="time-wheel-btn"
                  aria-label="Decrease minute"
                  onMouseDown={(e) => { e.preventDefault(); stepWheelMinute(-1); }}
                >
                  <ChevronDown size={13} />
                </button>
              </div>
            </div>
          </div>

          <div className="time-wheel-presets-label">Quick 15-min intervals (or type any minute above)</div>
          <div className="time-wheel-slots-list">
            {availableSlots.map((slot) => (
              <button
                key={slot}
                type="button"
                data-slot={slot}
                role="option"
                aria-selected={value === slot}
                className={`time-slot-option ${value === slot ? 'selected' : ''}`}
                onMouseDown={(e) => {
                  e.preventDefault();
                  handleSelect(slot);
                }}
              >
                {slot}
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
