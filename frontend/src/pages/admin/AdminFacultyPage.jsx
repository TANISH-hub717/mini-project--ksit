import React, { useState, useEffect, useCallback } from 'react';
import { api } from '../../services/api';
import ConfirmationDialog from '../../components/ConfirmationDialog';
import { formatDate } from '../../utils/dateFormat';
import {
  Users,
  Trash2,
  Search,
  AlertCircle,
  CheckCircle2,
  Mail,
  Phone,
  Building2,
  BadgeCheck
} from 'lucide-react';

export default function AdminFacultyPage() {
  const [faculty, setFaculty] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [searchQuery, setSearchQuery] = useState('');
  const [facultyToDelete, setFacultyToDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const loadFaculty = useCallback(async (query = '') => {
    setError('');
    try {
      const res = await api.getFacultyList(query);
      if (res.success && res.data) {
        setFaculty(res.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to load faculty directory.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadFaculty();
  }, [loadFaculty]);

  const handleConfirmDelete = async () => {
    if (!facultyToDelete || deleting) return;
    setDeleting(true);
    setError('');
    setSuccess('');
    try {
      const res = await api.deleteFacultyMember(facultyToDelete.id);
      if (res.success) {
        setSuccess(`Faculty member "${facultyToDelete.fullName}" has been deleted. Any pending or approved bookings were cancelled while historical audit records remain preserved.`);
        setFaculty((prev) => prev.filter((f) => f.id !== facultyToDelete.id));
        setFacultyToDelete(null);
      }
    } catch (err) {
      setError(err.message || 'Failed to delete faculty member.');
      setFacultyToDelete(null);
    } finally {
      setDeleting(false);
    }
  };

  const filteredFaculty = faculty.filter((f) => {
    const q = searchQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      (f.fullName || '').toLowerCase().includes(q) ||
      (f.email || '').toLowerCase().includes(q) ||
      (f.staffId || '').toLowerCase().includes(q) ||
      (f.department || '').toLowerCase().includes(q) ||
      (f.designation || '').toLowerCase().includes(q)
    );
  });

  return (
    <div className="admin-venues-page">
      <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '1rem' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
            <span className="role-tag admin" style={{ background: '#fee2e2', color: 'var(--color-ksit-maroon)', border: '1px solid #fca5a5', fontWeight: 700 }}>
              KSIT FACULTY DIRECTORY
            </span>
            <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
          </div>
          <h1 className="page-title">Faculty &amp; Staff Accounts</h1>
          <p className="page-subtitle">View registered faculty organisers, inspect booking counts, or remove faculty accounts when required.</p>
        </div>
      </div>

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1.25rem' }}>
          <CheckCircle2 size={18} />
          <span>{success}</span>
        </div>
      )}

      {error && (
        <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.25rem', gap: '1rem', flexWrap: 'wrap' }}>
        <span style={{ fontSize: '0.875rem', color: 'var(--color-text-secondary)' }}>
          Showing <strong>{filteredFaculty.length}</strong> faculty {filteredFaculty.length === 1 ? 'member' : 'members'}
        </span>

        <div style={{ position: 'relative', width: '320px', maxWidth: '100%' }}>
          <Search size={16} style={{ position: 'absolute', left: '0.75rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--color-text-muted)' }} />
          <input
            type="text"
            className="form-control"
            placeholder="Search by name, email, staff ID, dept..."
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            style={{ paddingLeft: '2.25rem', width: '100%' }}
          />
        </div>
      </div>

      {loading ? (
        <div className="empty-state">
          <p>Loading faculty directory...</p>
        </div>
      ) : filteredFaculty.length === 0 ? (
        <div className="empty-state">
          <Users size={44} className="empty-state-icon" />
          <h3 className="empty-state-title">No Faculty Members Found</h3>
          <p className="empty-state-desc">No registered faculty accounts matched your search criteria.</p>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="data-table">
            <thead>
              <tr>
                <th>Faculty Member</th>
                <th>Department &amp; Designation</th>
                <th>Contact</th>
                <th>Bookings</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredFaculty.map((member) => {
                const isActive = member.isActive ?? member.active ?? true;
                return (
                  <tr key={member.id}>
                    <td>
                      <div style={{ fontWeight: 700, color: 'var(--color-text-main)' }}>{member.fullName}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--color-text-muted)', display: 'flex', alignItems: 'center', gap: '0.3rem', marginTop: '0.15rem' }}>
                        <BadgeCheck size={12} />
                        <span>{member.staffId || 'No Staff ID'}</span>
                        {member.createdAt && <span>• Joined {formatDate(member.createdAt)}</span>}
                      </div>
                    </td>
                    <td>
                      <div style={{ fontSize: '0.85rem', fontWeight: 600, display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                        <Building2 size={13} style={{ color: 'var(--color-primary)' }} />
                        <span>{member.department || 'Academic Department'}</span>
                      </div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--color-text-secondary)', marginTop: '0.15rem' }}>
                        {member.designation || 'Faculty'}
                      </div>
                    </td>
                    <td>
                      <div style={{ fontSize: '0.82rem', display: 'flex', alignItems: 'center', gap: '0.35rem' }}>
                        <Mail size={13} style={{ color: 'var(--color-text-muted)' }} />
                        <span>{member.email}</span>
                      </div>
                      {member.phone && (
                        <div style={{ fontSize: '0.78rem', color: 'var(--color-text-muted)', display: 'flex', alignItems: 'center', gap: '0.35rem', marginTop: '0.15rem' }}>
                          <Phone size={12} />
                          <span>{member.phone}</span>
                        </div>
                      )}
                    </td>
                    <td>
                      <span className="status-badge confirmed">{member.totalBookings ?? 0} total</span>
                    </td>
                    <td>
                      <span className={`status-badge ${isActive ? 'confirmed' : 'cancelled'}`}>
                        {isActive ? 'Active' : 'Inactive'}
                      </span>
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <button
                        type="button"
                        className="btn btn-outline-danger btn-sm"
                        onClick={() => setFacultyToDelete(member)}
                        title={`Delete ${member.fullName}`}
                        aria-label={`Delete ${member.fullName}`}
                      >
                        <Trash2 size={14} />
                        <span>Delete</span>
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmationDialog
        isOpen={Boolean(facultyToDelete)}
        title="Delete Faculty Member"
        message={`Are you sure you want to delete "${facultyToDelete?.fullName}" (${facultyToDelete?.email})? This will immediately revoke their access and cancel any pending or approved bookings, while preserving historical audit records.`}
        confirmText="Delete Faculty"
        cancelText="Cancel"
        isDanger={true}
        loading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setFacultyToDelete(null)}
      />
    </div>
  );
}
