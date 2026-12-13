import React, { useState, useRef, useEffect, useMemo } from 'react';
import { Clock, ChevronDown } from 'lucide-react';

const TIME_SLOTS_24H = (() => {
  const slots = [];
  for (let h = 0; h < 24; h++) {
    for (const m of [0, 15, 30, 45]) {
      slots.push(`${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`);
    }
  }
  return slots;
})();

export default function TimeSlotPicker({
  id,
  value = '',
  onChange,
  placeholder = 'HH:MM (24h)',
  required = false,
  disabled = false,
  minTime = null
}) {
  const [open, setOpen] = useState(false);
  const [inputValue, setInputValue] = useState(value || '');
  const wrapperRef = useRef(null);
  const listRef = useRef(null);

  useEffect(() => {
    setInputValue(value || '');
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
    if (!minTime) return TIME_SLOTS_24H;
    return TIME_SLOTS_24H.filter((slot) => slot > minTime);
  }, [minTime]);

  useEffect(() => {
    if (open && listRef.current) {
      const target = listRef.current.querySelector('.time-slot-option.selected')
        || listRef.current.querySelector('[data-slot="09:00"]');
      if (target) {
        target.scrollIntoView({ block: 'nearest' });
      }
    }
  }, [open]);

  const handleInputChange = (e) => {
    const val = e.target.value;
    setInputValue(val);
    if (/^([01]\d|2[0-3]):(00|15|30|45)$/.test(val)) {
      onChange(val);
    } else if (val === '') {
      onChange('');
    }
  };

  const handleBlur = () => {
    if (!inputValue) {
      onChange('');
      return;
    }
    const trimmed = inputValue.trim();
    if (/^([01]?\d|2[0-3]):[0-5]\d$/.test(trimmed)) {
      const [hStr, mStr] = trimmed.split(':');
      const padded = `${String(Number(hStr)).padStart(2, '0')}:${mStr}`;
      setInputValue(padded);
      onChange(padded);
    }
  };

  const handleSelect = (slot) => {
    setInputValue(slot);
    onChange(slot);
    setOpen(false);
  };

  return (
    <div className="time-picker-wrapper" ref={wrapperRef}>
      <div className="time-picker-input-wrap">
        <Clock size={14} className="time-picker-icon" />
        <input
          id={id}
          type="text"
          inputMode="numeric"
          className="form-control time-picker-input"
          value={inputValue}
          placeholder={placeholder}
          onFocus={() => !disabled && setOpen(true)}
          onChange={handleInputChange}
          onBlur={handleBlur}
          onKeyDown={(e) => {
            if (e.key === 'Escape') setOpen(false);
            if (e.key === 'ArrowDown') {
              e.preventDefault();
              setOpen(true);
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
        >
          <ChevronDown size={15} />
        </button>
      </div>

      {open && !disabled && (
        <div className="time-picker-dropdown" ref={listRef} role="listbox">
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
      )}
    </div>
  );
}
