import React, { useState, useRef, useEffect } from 'react';
import { Clock, ChevronUp, ChevronDown, AlertCircle } from 'lucide-react';
import {
  formatTime12,
  to12HourParts,
  to24HourTime,
  parse12HourTo24Hour
} from '../utils/dateFormat';

const STRICT_24H_REGEX = /^([01]\d|2[0-3]):([0-5]\d)$/;
const INVALID_TIME_MSG = 'Enter a valid 12-hour time in hh:mm AM/PM format (hours 01–12, minutes 00–59).';

function pad2(num) {
  return String(num).padStart(2, '0');
}

function wrapHour12(h) {
  // Wraps 1..12 cyclically (0 -> 12, 13 -> 1)
  return ((((h - 1) % 12) + 12) % 12) + 1;
}

function wrapMinute(m) {
  return ((m % 60) + 60) % 60;
}

function getDefaultDraft12(value24, minTime24) {
  const existing = to12HourParts(value24);
  if (existing) return existing;

  if (minTime24 && STRICT_24H_REGEX.test(minTime24.trim())) {
    const [mh, mm] = minTime24.trim().split(':').map(Number);
    const total = Math.min(23 * 60 + 59, mh * 60 + mm + 30);
    const h24 = Math.floor(total / 60);
    const m = total % 60;
    return to12HourParts(`${pad2(h24)}:${pad2(m)}`) || { hour12: 9, minute: 0, period: 'AM' };
  }
  return { hour12: 9, minute: 0, period: 'AM' };
}

export default function TimeSlotPicker({
  id,
  value = '',
  onChange,
  placeholder = 'hh:mm AM/PM',
  required = false,
  disabled = false,
  minTime = null
}) {
  const [open, setOpen] = useState(false);
  const [inputValue, setInputValue] = useState(() => (value ? formatTime12(value) : ''));
  const [validationError, setValidationError] = useState('');
  const [popoverError, setPopoverError] = useState('');

  const initialDraft = getDefaultDraft12(value, minTime);
  const [draftHourText, setDraftHourText] = useState(pad2(initialDraft.hour12));
  const [draftMinText, setDraftMinText] = useState(pad2(initialDraft.minute));
  const [draftPeriod, setDraftPeriod] = useState(initialDraft.period);

  const wrapperRef = useRef(null);
  const inputRef = useRef(null);
  const hourWheelRef = useRef(null);
  const minWheelRef = useRef(null);
  const periodWheelRef = useRef(null);
  const hourInputRef = useRef(null);
  const minInputRef = useRef(null);
  const periodBtnRef = useRef(null);
  const confirmBtnRef = useRef(null);
  const touchYRef = useRef({ hour: null, minute: null, period: null });
  const suppressFocusOpenRef = useRef(false);

  useEffect(() => {
    const formatted12 = value ? formatTime12(value) : '';
    setInputValue(formatted12);
    if (formatted12) {
      setValidationError('');
      inputRef.current?.setCustomValidity?.('');
    }
  }, [value]);

  const openPopover = () => {
    if (disabled) return;
    const typed24 = parse12HourTo24Hour(inputValue);
    const draft = getDefaultDraft12(typed24 || value, minTime);
    setDraftHourText(pad2(draft.hour12));
    setDraftMinText(pad2(draft.minute));
    setDraftPeriod(draft.period);
    setPopoverError('');
    setOpen(true);
  };

  // Automatically focus Hour selector when the popover opens
  useEffect(() => {
    if (!open) return undefined;
    const rafId = requestAnimationFrame(() => {
      hourInputRef.current?.focus();
      hourInputRef.current?.select();
    });
    return () => cancelAnimationFrame(rafId);
  }, [open]);

  const closePopoverSafely = (returnFocusToTrigger = false) => {
    setPopoverError('');
    setOpen(false);
    if (returnFocusToTrigger) {
      suppressFocusOpenRef.current = true;
      requestAnimationFrame(() => {
        inputRef.current?.focus();
      });
    }
  };

  // Close without applying unconfirmed changes when clicking outside or pressing Escape
  useEffect(() => {
    if (!open) return undefined;
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
        setPopoverError('');
      }
    };
    const handleEsc = (e) => {
      if (e.key === 'Escape') {
        e.preventDefault();
        e.stopPropagation();
        closePopoverSafely(true);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleEsc, true);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleEsc, true);
    };
  }, [open]);

  const parseDraftHour12 = () => {
    if (draftHourText === '' || !/^\d{1,2}$/.test(draftHourText)) return null;
    const n = Number(draftHourText);
    return n >= 1 && n <= 12 ? n : null;
  };

  const parseDraftMinute = () => {
    if (draftMinText === '' || !/^\d{1,2}$/.test(draftMinText)) return null;
    const n = Number(draftMinText);
    return n >= 0 && n <= 59 ? n : null;
  };

  const stepHour = (delta) => {
    setPopoverError('');
    const cur = parseDraftHour12();
    const base = cur != null ? cur : 9;
    setDraftHourText(pad2(wrapHour12(base + delta)));
  };

  const stepMinute = (deltaDir) => {
    setPopoverError('');
    const cur = parseDraftMinute();
    const base = cur != null ? cur : 0;
    const step = base % 15 === 0 ? 15 * deltaDir : deltaDir;
    setDraftMinText(pad2(wrapMinute(base + step)));
  };

  const togglePeriod = (nextVal = null) => {
    setPopoverError('');
    setDraftPeriod((prev) => (nextVal || (prev === 'AM' ? 'PM' : 'AM')));
  };

  // Non-passive mouse wheel listeners so scrolling rotates Hour, Minute, and AM/PM columns cleanly
  useEffect(() => {
    if (!open) return undefined;
    const hEl = hourWheelRef.current;
    const mEl = minWheelRef.current;
    const pEl = periodWheelRef.current;

    const onHourWheel = (e) => {
      e.preventDefault();
      if (e.deltaY === 0) return;
      stepHour(e.deltaY > 0 ? 1 : -1);
    };
    const onMinWheel = (e) => {
      e.preventDefault();
      if (e.deltaY === 0) return;
      stepMinute(e.deltaY > 0 ? 1 : -1);
    };
    const onPeriodWheel = (e) => {
      e.preventDefault();
      if (e.deltaY === 0) return;
      togglePeriod(e.deltaY > 0 ? 'PM' : 'AM');
    };

    hEl?.addEventListener('wheel', onHourWheel, { passive: false });
    mEl?.addEventListener('wheel', onMinWheel, { passive: false });
    pEl?.addEventListener('wheel', onPeriodWheel, { passive: false });
    return () => {
      hEl?.removeEventListener('wheel', onHourWheel);
      mEl?.removeEventListener('wheel', onMinWheel);
      pEl?.removeEventListener('wheel', onPeriodWheel);
    };
  });

  const commitTime24 = (time24) => {
    const display12 = formatTime12(time24);
    setInputValue(display12);
    setValidationError('');
    inputRef.current?.setCustomValidity?.('');
    onChange(time24);
  };

  const handleConfirmPopover = () => {
    const h12 = parseDraftHour12();
    if (h12 == null) {
      setPopoverError('Hours must be between 01 and 12.');
      hourInputRef.current?.focus();
      hourInputRef.current?.select();
      return;
    }
    const m = parseDraftMinute();
    if (m == null) {
      setPopoverError('Minutes must be between 00 and 59.');
      minInputRef.current?.focus();
      minInputRef.current?.select();
      return;
    }
    const converted24 = to24HourTime(h12, m, draftPeriod);
    if (!converted24) {
      setPopoverError(INVALID_TIME_MSG);
      return;
    }
    commitTime24(converted24);
    closePopoverSafely(false);
  };

  const handleCancelPopover = () => {
    closePopoverSafely(true);
  };

  const handleHourConfirm = () => {
    const h = parseDraftHour12();
    if (h == null) {
      setPopoverError('Hours must be between 01 and 12.');
      hourInputRef.current?.focus();
      hourInputRef.current?.select();
      return;
    }
    setDraftHourText(pad2(h));
    setPopoverError('');
    minInputRef.current?.focus();
    minInputRef.current?.select();
  };

  const handleMinuteConfirm = () => {
    const m = parseDraftMinute();
    if (m == null) {
      setPopoverError('Minutes must be between 00 and 59.');
      minInputRef.current?.focus();
      minInputRef.current?.select();
      return;
    }
    setDraftMinText(pad2(m));
    setPopoverError('');
    periodBtnRef.current?.focus();
  };

  const handlePeriodConfirm = () => {
    setPopoverError('');
    confirmBtnRef.current?.focus();
  };

  const handleHourTextChange = (e) => {
    const raw = e.target.value;
    // Support direct entry such as "02:35" or "02:35 PM" starting from Hour selector
    if (raw.includes(':')) {
      const [hPart, rest = ''] = raw.split(':');
      const hDigits = hPart.replace(/\D/g, '').slice(0, 2);
      const mDigits = rest.replace(/[^0-9]/g, '').slice(0, 2);
      const periodMatch = /(AM|PM)/i.exec(rest);
      if (periodMatch) {
        setDraftPeriod(periodMatch[1].toUpperCase());
      }
      if (hDigits !== '' && Number(hDigits) >= 1 && Number(hDigits) <= 12) {
        setDraftHourText(pad2(Number(hDigits)));
        if (mDigits !== '') {
          setDraftMinText(mDigits);
          if (Number(mDigits) <= 59) {
            setPopoverError('');
          } else {
            setPopoverError('Minutes must be between 00 and 59.');
          }
        } else {
          setPopoverError('');
        }
        requestAnimationFrame(() => {
          minInputRef.current?.focus();
          if (!mDigits) minInputRef.current?.select();
        });
        return;
      }
    }

    const clean = raw.replace(/\D/g, '').slice(0, 2);
    setDraftHourText(clean);
    if (clean !== '' && (Number(clean) < 1 || Number(clean) > 12)) {
      if (clean !== '0' && clean !== '1') {
        setPopoverError('Hours must be between 01 and 12.');
      } else if (clean.length === 2) {
        setPopoverError('Hours must be between 01 and 12.');
      } else {
        setPopoverError('');
      }
    } else {
      setPopoverError('');
    }
  };

  const handleMinuteTextChange = (e) => {
    const raw = e.target.value;
    if (/a/i.test(raw)) setDraftPeriod('AM');
    if (/p/i.test(raw)) setDraftPeriod('PM');
    const clean = raw.replace(/\D/g, '').slice(0, 2);
    setDraftMinText(clean);
    if (clean !== '' && Number(clean) > 59) {
      setPopoverError('Minutes must be between 00 and 59.');
    } else {
      setPopoverError('');
    }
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

    const parsed24 = parse12HourTo24Hour(raw);
    if (parsed24) {
      const p = to12HourParts(parsed24);
      if (p) {
        setDraftHourText(pad2(p.hour12));
        setDraftMinText(pad2(p.minute));
        setDraftPeriod(p.period);
      }
      onChange(parsed24);
    } else if (value) {
      onChange('');
    }
  };

  const validateAndNormalizeInput = (rawText) => {
    const trimmed = (rawText || '').trim();
    if (!trimmed) {
      setInputValue('');
      setValidationError('');
      inputRef.current?.setCustomValidity?.('');
      onChange('');
      return true;
    }

    const parsed24 = parse12HourTo24Hour(trimmed);
    if (parsed24) {
      commitTime24(parsed24);
      return true;
    }

    setValidationError(INVALID_TIME_MSG);
    inputRef.current?.setCustomValidity?.(INVALID_TIME_MSG);
    onChange('');
    return false;
  };

  const handleInputBlur = (e) => {
    if (wrapperRef.current && e.relatedTarget && wrapperRef.current.contains(e.relatedTarget)) {
      return;
    }
    validateAndNormalizeInput(inputValue);
  };

  const activeHour = parseDraftHour12() ?? 9;
  const activeMinute = parseDraftMinute() ?? 0;
  const minuteStep = activeMinute % 15 === 0 ? 15 : 1;

  const prevHour = wrapHour12(activeHour - 1);
  const nextHour = wrapHour12(activeHour + 1);
  const prevMinute = wrapMinute(activeMinute - minuteStep);
  const nextMinute = wrapMinute(activeMinute + minuteStep);
  const oppositePeriod = draftPeriod === 'AM' ? 'PM' : 'AM';

  return (
    <div className="time-picker-wrapper" ref={wrapperRef}>
      <div className="time-picker-input-wrap">
        <Clock size={15} className="time-picker-icon" />
        <input
          ref={inputRef}
          id={id}
          type="text"
          className={`form-control time-picker-input ${validationError ? 'input-error' : ''}`}
          value={inputValue}
          placeholder={placeholder}
          aria-invalid={Boolean(validationError)}
          aria-expanded={open}
          aria-haspopup="dialog"
          onClick={openPopover}
          onFocus={() => {
            if (suppressFocusOpenRef.current) {
              suppressFocusOpenRef.current = false;
              return;
            }
            if (!open) openPopover();
          }}
          onChange={handleInputChange}
          onBlur={handleInputBlur}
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
              if (!open) openPopover();
              return;
            }
            if (e.key === 'Enter') {
              const ok = validateAndNormalizeInput(inputValue);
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
      </div>

      {validationError && (
        <div className="time-picker-error" role="alert">
          <AlertCircle size={12} />
          <span>{validationError}</span>
        </div>
      )}

      {open && !disabled && (
        <div
          className="time-picker-dropdown time-wheel-popover"
          role="dialog"
          aria-label="Select 12-hour time"
        >
          <div className="time-wheel-columns">
            {/* Hour Wheel (01–12) */}
            <div
              ref={hourWheelRef}
              className="time-wheel-column"
              onTouchStart={(e) => {
                touchYRef.current.hour = e.touches[0].clientY;
              }}
              onTouchMove={(e) => {
                if (touchYRef.current.hour == null) return;
                const dy = e.touches[0].clientY - touchYRef.current.hour;
                if (Math.abs(dy) >= 22) {
                  stepHour(dy < 0 ? 1 : -1);
                  touchYRef.current.hour = e.touches[0].clientY;
                }
              }}
              onTouchEnd={() => {
                touchYRef.current.hour = null;
              }}
            >
              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Previous hour"
                tabIndex={-1}
                onClick={() => stepHour(-1)}
              >
                <ChevronUp size={16} />
              </button>

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => stepHour(-1)}
                tabIndex={-1}
              >
                {pad2(prevHour)}
              </button>

              <input
                ref={hourInputRef}
                type="text"
                inputMode="numeric"
                maxLength={8}
                className={`time-wheel-center-input ${parseDraftHour12() == null && draftHourText !== '' ? 'is-invalid' : ''}`}
                aria-label="Hour (01 to 12)"
                value={draftHourText}
                onChange={handleHourTextChange}
                onBlur={() => {
                  const h = parseDraftHour12();
                  if (h != null) setDraftHourText(pad2(h));
                }}
                onKeyDown={(e) => {
                  if (e.key === 'ArrowUp') {
                    e.preventDefault();
                    e.stopPropagation();
                    stepHour(-1);
                  } else if (e.key === 'ArrowDown') {
                    e.preventDefault();
                    e.stopPropagation();
                    stepHour(1);
                  } else if (e.key === 'Enter') {
                    e.preventDefault();
                    e.stopPropagation();
                    handleHourConfirm();
                  } else if (e.key === 'Tab' && e.shiftKey) {
                    e.preventDefault();
                    closePopoverSafely(true);
                  }
                }}
              />

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => stepHour(1)}
                tabIndex={-1}
              >
                {pad2(nextHour)}
              </button>

              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Next hour"
                tabIndex={-1}
                onClick={() => stepHour(1)}
              >
                <ChevronDown size={16} />
              </button>
            </div>

            <span className="time-wheel-separator" aria-hidden="true">:</span>

            {/* Minute Wheel (15-min default steps, manual 00–59 edit supported) */}
            <div
              ref={minWheelRef}
              className="time-wheel-column"
              onTouchStart={(e) => {
                touchYRef.current.minute = e.touches[0].clientY;
              }}
              onTouchMove={(e) => {
                if (touchYRef.current.minute == null) return;
                const dy = e.touches[0].clientY - touchYRef.current.minute;
                if (Math.abs(dy) >= 22) {
                  stepMinute(dy < 0 ? 1 : -1);
                  touchYRef.current.minute = e.touches[0].clientY;
                }
              }}
              onTouchEnd={() => {
                touchYRef.current.minute = null;
              }}
            >
              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Previous minute"
                tabIndex={-1}
                onClick={() => stepMinute(-1)}
              >
                <ChevronUp size={16} />
              </button>

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => stepMinute(-1)}
                tabIndex={-1}
              >
                {pad2(prevMinute)}
              </button>

              <input
                ref={minInputRef}
                type="text"
                inputMode="numeric"
                maxLength={4}
                className={`time-wheel-center-input ${parseDraftMinute() == null && draftMinText !== '' ? 'is-invalid' : ''}`}
                aria-label="Minute (00 to 59)"
                value={draftMinText}
                onChange={handleMinuteTextChange}
                onBlur={() => {
                  const m = parseDraftMinute();
                  if (m != null) setDraftMinText(pad2(m));
                }}
                onKeyDown={(e) => {
                  if (e.key === 'ArrowUp') {
                    e.preventDefault();
                    e.stopPropagation();
                    stepMinute(-1);
                  } else if (e.key === 'ArrowDown') {
                    e.preventDefault();
                    e.stopPropagation();
                    stepMinute(1);
                  } else if (e.key === 'Enter') {
                    e.preventDefault();
                    e.stopPropagation();
                    handleMinuteConfirm();
                  }
                }}
              />

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => stepMinute(1)}
                tabIndex={-1}
              >
                {pad2(nextMinute)}
              </button>

              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Next minute"
                tabIndex={-1}
                onClick={() => stepMinute(1)}
              >
                <ChevronDown size={16} />
              </button>
            </div>

            {/* Period Wheel (AM / PM) */}
            <div
              ref={periodWheelRef}
              className="time-wheel-column time-wheel-period-col"
              onTouchStart={(e) => {
                touchYRef.current.period = e.touches[0].clientY;
              }}
              onTouchMove={(e) => {
                if (touchYRef.current.period == null) return;
                const dy = e.touches[0].clientY - touchYRef.current.period;
                if (Math.abs(dy) >= 22) {
                  togglePeriod();
                  touchYRef.current.period = e.touches[0].clientY;
                }
              }}
              onTouchEnd={() => {
                touchYRef.current.period = null;
              }}
            >
              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Previous period"
                tabIndex={-1}
                onClick={() => togglePeriod('AM')}
              >
                <ChevronUp size={16} />
              </button>

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => togglePeriod(oppositePeriod)}
                tabIndex={-1}
              >
                {draftPeriod === 'PM' ? 'AM' : ''}
              </button>

              <button
                ref={periodBtnRef}
                type="button"
                className="time-wheel-center-input time-wheel-period-btn"
                aria-label={`Period (${draftPeriod})`}
                onClick={() => togglePeriod()}
                onKeyDown={(e) => {
                  if (e.key === 'ArrowUp') {
                    e.preventDefault();
                    e.stopPropagation();
                    togglePeriod('AM');
                  } else if (e.key === 'ArrowDown') {
                    e.preventDefault();
                    e.stopPropagation();
                    togglePeriod('PM');
                  } else if (e.key === 'a' || e.key === 'A') {
                    e.preventDefault();
                    togglePeriod('AM');
                  } else if (e.key === 'p' || e.key === 'P') {
                    e.preventDefault();
                    togglePeriod('PM');
                  } else if (e.key === 'Enter') {
                    e.preventDefault();
                    e.stopPropagation();
                    handlePeriodConfirm();
                  }
                }}
              >
                {draftPeriod}
              </button>

              <button
                type="button"
                className="time-wheel-neighbor"
                onClick={() => togglePeriod(oppositePeriod)}
                tabIndex={-1}
              >
                {draftPeriod === 'AM' ? 'PM' : ''}
              </button>

              <button
                type="button"
                className="time-wheel-arrow"
                aria-label="Next period"
                tabIndex={-1}
                onClick={() => togglePeriod('PM')}
              >
                <ChevronDown size={16} />
              </button>
            </div>
          </div>

          {popoverError && (
            <div className="time-wheel-popover-error" role="alert">
              {popoverError}
            </div>
          )}

          <div className="time-wheel-actions">
            <button
              type="button"
              className="time-wheel-cancel-btn"
              onClick={handleCancelPopover}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault();
                  e.stopPropagation();
                  handleCancelPopover();
                }
              }}
            >
              Cancel
            </button>
            <button
              ref={confirmBtnRef}
              type="button"
              className="time-wheel-confirm-btn"
              onClick={handleConfirmPopover}
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault();
                  e.stopPropagation();
                  handleConfirmPopover();
                } else if (e.key === 'Tab' && !e.shiftKey) {
                  setOpen(false);
                }
              }}
            >
              Select Time
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
