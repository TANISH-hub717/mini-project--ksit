import React, { useState, useEffect } from 'react';
import { api } from '../services/api';
import FormFieldLabel from './FormFieldLabel';
import { useFormEnterNavigation } from '../utils/formNavigation';
import { X, Building2, Plus, AlertCircle } from 'lucide-react';

export default function InlineDepartmentModal({ isOpen, onClose, onCreated }) {
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  const [type, setType] = useState('DEPARTMENT');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const { formRef, handleKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (!isOpen) return;
    const onEsc = (e) => {
      if (e.key === 'Escape' && !loading && onClose) onClose();
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [isOpen, loading, onClose]);

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!name.trim()) {
      setError('Please provide a department or club name.');
      return;
    }

    setLoading(true);
    try {
      const hasToken = Boolean(localStorage.getItem('college_venue_token'));
      if (!hasToken) {
        if (onCreated) {
          onCreated({
            id: `custom-${Date.now()}`,
            name: name.trim(),
            code: code.trim() ? code.trim().toUpperCase() : null,
            type: type || 'DEPARTMENT'
          });
        }
        onClose();
        setName('');
        setCode('');
        return;
      }

      const res = await api.createDepartment({
        name: name.trim(),
        code: code.trim() ? code.trim().toUpperCase() : null,
        type: type || 'DEPARTMENT'
      });

      if (res.success && res.data) {
        if (onCreated) onCreated(res.data);
        onClose();
        setName('');
        setCode('');
      } else {
        setError(res.message || 'Failed to create department');
      }
    } catch (err) {
      setError(err.message || 'Error creating department');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '440px' }}>
        <div className="modal-header">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <Building2 size={18} style={{ color: 'var(--color-primary)' }} />
            <h3 className="modal-title">Add Department or Club</h3>
          </div>
          <button className="btn-close" onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit}>
          <div className="modal-body">
            {error && (
              <div className="alert alert-error">
                <AlertCircle size={16} />
                <span>{error}</span>
              </div>
            )}

            <div className="form-group">
              <FormFieldLabel required>Classification Type</FormFieldLabel>
              <select
                className="form-control"
                value={type}
                onChange={(e) => setType(e.target.value)}
              >
                <option value="DEPARTMENT">Academic Department</option>
                <option value="CLUB">Student Club / Society</option>
                <option value="CELL">Institutional Cell (Placement, IQAC, etc.)</option>
                <option value="COMMITTEE">Campus Committee</option>
                <option value="OTHER">Other Administrative Unit</option>
              </select>
            </div>

            <div className="form-group">
              <FormFieldLabel required>Full Name</FormFieldLabel>
              <input
                type="text"
                className="form-control"
                value={name}
                onChange={(e) => setName(e.target.value)}
                required
              />
            </div>

            <div className="form-group">
              <FormFieldLabel optional>Short Code / Acronym</FormFieldLabel>
              <input
                type="text"
                className="form-control"
                value={code}
                onChange={(e) => setCode(e.target.value)}
              />
            </div>
          </div>

          <div className="modal-footer">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onClose}
              disabled={loading}
            >
              Cancel
            </button>
            <button
              type="submit"
              className="btn btn-primary btn-sm"
              disabled={loading}
            >
              <Plus size={16} />
              <span>{loading ? 'Adding...' : 'Add to Catalog'}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
