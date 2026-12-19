import React, { useEffect, useRef, useState, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import { Bell, CheckCheck, Clock } from 'lucide-react';
import { formatDateTime } from '../utils/dateFormat';

export default function NotificationBell({ onNavigate }) {
  const { isAuthenticated, isAdmin, isOnboarding } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(false);
  const wrapperRef = useRef(null);

  const loadNotifications = useCallback(async (silent = true) => {
    if (!isAuthenticated || isOnboarding) return;
    try {
      if (!silent) setLoading(true);
      const res = await api.getNotifications();
      setNotifications(res.data?.notifications || []);
      setUnreadCount(res.data?.unreadCount || 0);
    } catch {
      // Keep UI quiet on background poll failure
    } finally {
      if (!silent) setLoading(false);
    }
  }, [isAuthenticated, isOnboarding]);

  useEffect(() => {
    if (!isAuthenticated || isOnboarding) return;
    loadNotifications(true);
    const interval = setInterval(() => loadNotifications(true), 30000);
    return () => clearInterval(interval);
  }, [isAuthenticated, isOnboarding, loadNotifications]);

  useEffect(() => {
    const handleOutside = (e) => {
      if (wrapperRef.current && !wrapperRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    const handleEsc = (e) => {
      if (e.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    if (open) {
      document.addEventListener('keydown', handleEsc);
    }
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleEsc);
    };
  }, [open]);

  if (!isAuthenticated || isOnboarding) return null;

  const handleToggle = () => {
    const next = !open;
    setOpen(next);
    if (next) loadNotifications(false);
  };

  const handleItemClick = async (item) => {
    if (!item.isRead) {
      try {
        await api.markNotificationAsRead(item.id);
        setNotifications((prev) => prev.map((n) => (n.id === item.id ? { ...n, isRead: true } : n)));
        setUnreadCount((c) => Math.max(0, c - 1));
      } catch {
        // ignore
      }
    }
    setOpen(false);
    if (onNavigate) onNavigate();

    if (isAdmin) {
      if (item.notificationType?.startsWith('FACULTY_REGISTRATION')) {
        navigate('/admin/faculty');
      } else if (item.notificationType?.includes('REQUESTED')) {
        navigate('/admin/change-requests');
      } else {
        navigate('/admin/requests');
      }
    } else {
      navigate(item.bookingId ? `/bookings?bookingId=${item.bookingId}` : '/bookings');
    }
  };

  const handleMarkAllRead = async () => {
    try {
      await api.markAllNotificationsAsRead();
      setNotifications((prev) => prev.map((n) => ({ ...n, isRead: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  };

  return (
    <div className="notif-bell-wrapper" ref={wrapperRef}>
      <button
        type="button"
        className="notif-bell-btn"
        onClick={handleToggle}
        aria-label="Notifications"
        title="Notifications"
      >
        <Bell size={17} />
        {unreadCount > 0 && (
          <span className="notif-badge">{unreadCount > 99 ? '99+' : unreadCount}</span>
        )}
      </button>

      {open && (
        <div className="notif-dropdown">
          <div className="notif-dropdown-header">
            <span>Notifications {unreadCount > 0 ? `(${unreadCount})` : ''}</span>
            {unreadCount > 0 && (
              <button type="button" className="notif-mark-all-btn" onClick={handleMarkAllRead}>
                <CheckCheck size={13} /> Mark all read
              </button>
            )}
          </div>

          <div className="notif-dropdown-list">
            {loading ? (
              <div className="notif-empty">Loading notifications...</div>
            ) : notifications.length === 0 ? (
              <div className="notif-empty">No notifications yet.</div>
            ) : (
              notifications.map((n) => (
                <button
                  key={n.id}
                  type="button"
                  className={`notif-item ${n.isRead ? 'read' : 'unread'}`}
                  onClick={() => handleItemClick(n)}
                >
                  <div className="notif-item-top">
                    <span className="notif-item-title">{n.title}</span>
                    {!n.isRead && <span className="notif-unread-dot" />}
                  </div>
                  <div className="notif-item-msg">{n.message}</div>
                  <div className="notif-item-time">
                    <Clock size={11} /> {formatDateTime(n.createdAt)}
                  </div>
                </button>
              ))
            )}
          </div>
        </div>
      )}
    </div>
  );
}
