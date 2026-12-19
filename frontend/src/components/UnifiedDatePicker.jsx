import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Calendar as CalendarIcon, ChevronLeft, ChevronRight, X } from 'lucide-react';
import { formatDate } from '../utils/dateFormat';

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December'
];

const WEEKDAYS = ['Su', 'Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa'];

function toIsoDate(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function parseIsoDate(iso) {
  if (!iso || !/^\d{4}-\d{2}-\d{2}$/.test(iso)) return null;
  const [y, m, d] = iso.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  if (dt.getFullYear() !== y || dt.getMonth() !== m - 1 || dt.getDate() !== d) return null;
  return dt;
}

export default function UnifiedDatePicker({
  id,
  value = '',
  onChange,
  min = '',
  max = '',
  placeholder = 'Select date',
  ariaLabel = 'Select date',
  disabled = false,
  required = false,
  clearable = false,
  compact = false,
  className = ''
}) {
  const containerRef = useRef(null);
  const [isOpen, setIsOpen] = useState(false);
  const [activeTab, setActiveTab] = useState('month'); // 'month' | 'year'

  const todayIso = useMemo(() => toIsoDate(new Date()), []);
  const initialRefDate = useMemo(() => parseIsoDate(value) || parseIsoDate(min) || new Date(), [value, min]);

  const [viewYear, setViewYear] = useState(() => initialRefDate.getFullYear());
  const [viewMonth, setViewMonth] = useState(() => initialRefDate.getMonth());
  const [yearWindowStart, setYearWindowStart] = useState(() => Math.floor(initialRefDate.getFullYear() / 12) * 12);

  // Sync popup view when opened
  const openPopup = () => {
    if (disabled) return;
    const base = parseIsoDate(value) || parseIsoDate(min) || new Date();
    setViewYear(base.getFullYear());
    setViewMonth(base.getMonth());
    setYearWindowStart(Math.floor(base.getFullYear() / 12) * 12);
    setActiveTab('month');
    setIsOpen(true);
  };

  // Close on outside click or Escape without modifying value
  useEffect(() => {
    if (!isOpen) return;
    const onMouseDown = (e) => {
      if (containerRef.current && !containerRef.current.contains(e.target)) {
        setIsOpen(false);
      }
    };
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', onMouseDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onMouseDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [isOpen]);

  const isDateDisabled = (iso) => {
    if (min && iso < min) return true;
    if (max && iso > max) return true;
    return false;
  };

  const daysGrid = useMemo(() => {
    const first = new Date(viewYear, viewMonth, 1);
    const offset = first.getDay();
    const start = new Date(viewYear, viewMonth, 1 - offset);
    const cells = [];
    for (let i = 0; i < 42; i++) {
      const dt = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i);
      const iso = toIsoDate(dt);
      cells.push({
        iso,
        day: dt.getDate(),
        inMonth: dt.getMonth() === viewMonth && dt.getFullYear() === viewYear
      });
    }
    return cells;
  }, [viewYear, viewMonth]);

  const yearsGrid = useMemo(() => {
    const arr = [];
    for (let i = 0; i < 12; i++) {
      arr.push(yearWindowStart + i);
    }
    return arr;
  }, [yearWindowStart]);

  const handlePrevMonth = () => {
    const prev = new Date(viewYear, viewMonth - 1, 1);
    setViewYear(prev.getFullYear());
    setViewMonth(prev.getMonth());
  };

  const handleNextMonth = () => {
    const next = new Date(viewYear, viewMonth + 1, 1);
    setViewYear(next.getFullYear());
    setViewMonth(next.getMonth());
  };

  const handleSelectDay = (iso) => {
    if (isDateDisabled(iso)) return;
    if (onChange) onChange(iso);
    setIsOpen(false);
  };

  const handleSelectYear = (yr) => {
    setViewYear(yr);
    setActiveTab('month');
  };

  const handleTodayClick = () => {
    if (isDateDisabled(todayIso)) {
      const now = new Date();
      setViewYear(now.getFullYear());
      setViewMonth(now.getMonth());
      setActiveTab('month');
      return;
    }
    if (onChange) onChange(todayIso);
    setIsOpen(false);
  };

  const handleClear = (e) => {
    e.stopPropagation();
    if (onChange) onChange('');
    setIsOpen(false);
  };

  const displayLabel = value ? formatDate(value) : placeholder;

  return (
    <div
      ref={containerRef}
      className={`udp-wrapper ${compact ? 'udp-compact' : ''} ${className}`.trim()}
      data-value={value || ''}
    >
      <div className="udp-trigger-row">
        <button
          id={id}
          type="button"
          className={`udp-trigger ${!value ? 'is-placeholder' : ''} ${isOpen ? 'is-open' : ''}`}
          data-udp-trigger="true"
          data-required={required ? 'true' : undefined}
          aria-label={ariaLabel}
          aria-haspopup="dialog"
          aria-expanded={isOpen}
          aria-required={required}
          disabled={disabled}
          onClick={() => (isOpen ? setIsOpen(false) : openPopup())}
        >
          <CalendarIcon size={15} className="udp-trigger-icon" />
          <span className="udp-trigger-text">{displayLabel}</span>
        </button>

        {clearable && value && !disabled && (
          <button
            type="button"
            className="udp-clear-btn"
            aria-label="Clear date"
            title="Clear date"
            onClick={handleClear}
          >
            <X size={13} />
          </button>
        )}
      </div>

      {isOpen && (
        <div className="udp-popover" role="dialog" aria-label="Date picker">
          {/* Combined Month / Year Tabs */}
          <div className="udp-tabs" role="tablist">
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'month'}
              className={`udp-tab-btn ${activeTab === 'month' ? 'active' : ''}`}
              onClick={() => setActiveTab('month')}
            >
              Month
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={activeTab === 'year'}
              className={`udp-tab-btn ${activeTab === 'year' ? 'active' : ''}`}
              onClick={() => {
                setYearWindowStart(Math.floor(viewYear / 12) * 12);
                setActiveTab('year');
              }}
            >
              Year
            </button>
          </div>

          {activeTab === 'month' ? (
            <>
              <div className="udp-nav-header">
                <button
                  type="button"
                  className="udp-nav-arrow"
                  onClick={handlePrevMonth}
                  aria-label="Previous month"
                >
                  <ChevronLeft size={15} />
                </button>
                <span className="udp-nav-title">
                  {MONTH_NAMES[viewMonth]} {viewYear}
                </span>
                <button
                  type="button"
                  className="udp-nav-arrow"
                  onClick={handleNextMonth}
                  aria-label="Next month"
                >
                  <ChevronRight size={15} />
                </button>
              </div>

              <div className="udp-weekdays">
                {WEEKDAYS.map((wd) => (
                  <span key={wd} className="udp-weekday">{wd}</span>
                ))}
              </div>

              <div className="udp-days-grid">
                {daysGrid.map(({ iso, day, inMonth }) => {
                  const isSelected = iso === value;
                  const isToday = iso === todayIso;
                  const isDisabled = isDateDisabled(iso);
                  return (
                    <button
                      key={iso}
                      type="button"
                      disabled={isDisabled}
                      data-date={iso}
                      className={[
                        'udp-day-btn',
                        !inMonth ? 'outside' : '',
                        isToday ? 'today' : '',
                        isSelected ? 'selected' : ''
                      ].filter(Boolean).join(' ')}
                      onClick={() => handleSelectDay(iso)}
                    >
                      {day}
                    </button>
                  );
                })}
              </div>
            </>
          ) : (
            <>
              <div className="udp-nav-header">
                <button
                  type="button"
                  className="udp-nav-arrow"
                  onClick={() => setYearWindowStart((y) => y - 12)}
                  aria-label="Previous years"
                >
                  <ChevronLeft size={15} />
                </button>
                <span className="udp-nav-title">
                  {yearWindowStart} – {yearWindowStart + 11}
                </span>
                <button
                  type="button"
                  className="udp-nav-arrow"
                  onClick={() => setYearWindowStart((y) => y + 12)}
                  aria-label="Next years"
                >
                  <ChevronRight size={15} />
                </button>
              </div>

              <div className="udp-years-grid">
                {yearsGrid.map((yr) => (
                  <button
                    key={yr}
                    type="button"
                    data-year={yr}
                    className={`udp-year-btn ${yr === viewYear ? 'selected' : ''}`}
                    onClick={() => handleSelectYear(yr)}
                  >
                    {yr}
                  </button>
                ))}
              </div>
            </>
          )}

          <div className="udp-footer">
            <button
              type="button"
              className="udp-footer-btn udp-today-btn"
              onClick={handleTodayClick}
              disabled={isDateDisabled(todayIso)}
            >
              Today
            </button>
            <button
              type="button"
              className="udp-footer-btn"
              onClick={() => setIsOpen(false)}
            >
              Close
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
