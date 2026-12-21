import React, { useState, useEffect, useCallback } from 'react';
import { api } from '../../services/api';
import FormFieldLabel from '../../components/FormFieldLabel';
import { useFormEnterNavigation } from '../../utils/formNavigation';
import {
  Layers,
  Award,
  Plus,
  Edit,
  Power,
  Trash2,
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  X,
  Search,
  Building2,
  ArrowUp,
  ArrowDown,
  GripVertical
} from 'lucide-react';

export default function AdminDepartmentsPage() {
  const [activeTab, setActiveTab] = useState('DEPARTMENTS'); // 'DEPARTMENTS' | 'DESIGNATIONS'
  const [departments, setDepartments] = useState([]);
  const [designations, setDesignations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [searchQuery, setSearchQuery] = useState('');

  // Department Modal
  const [showDeptModal, setShowDeptModal] = useState(false);
  const [editingDept, setEditingDept] = useState(null);
  const [deptName, setDeptName] = useState('');
  const [deptType, setDeptType] = useState('DEPARTMENT');
  const [deptDescription, setDeptDescription] = useState('');

  // Designation Modal
  const [showDesigModal, setShowDesigModal] = useState(false);
  const [editingDesig, setEditingDesig] = useState(null);
  const [desigTitle, setDesigTitle] = useState('');
  const [desigDescription, setDesigDescription] = useState('');

  // Delete / Safe Reassign Modal
  const [deleteTarget, setDeleteTarget] = useState(null); // { kind: 'DEPARTMENT'|'DESIGNATION', item }
  const [reassignToId, setReassignToId] = useState('');
  const [deleting, setDeleting] = useState(false);
  const [reordering, setReordering] = useState(false);
  const [draggedItem, setDraggedItem] = useState(null); // { kind, id }

  const [modalLoading, setModalLoading] = useState(false);
  const { formRef: deptFormRef, handleKeyDown: handleDeptKeyDown } = useFormEnterNavigation();
  const { formRef: desigFormRef, handleKeyDown: handleDesigKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (!showDeptModal && !showDesigModal && !deleteTarget) return;
    const onEsc = (e) => {
      if (e.key !== 'Escape' || modalLoading || deleting) return;
      if (deleteTarget) {
        setDeleteTarget(null);
      } else if (showDeptModal) {
        setShowDeptModal(false);
      } else if (showDesigModal) {
        setShowDesigModal(false);
      }
    };
    document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [showDeptModal, showDesigModal, deleteTarget, modalLoading, deleting]);

  const loadCatalogs = useCallback(async () => {
    setError('');
    try {
      const [deptRes, desigRes] = await Promise.all([
        api.getAdminDepartments(),
        api.getAdminDesignations()
      ]);
      if (deptRes.success && deptRes.data) {
        setDepartments(deptRes.data);
      }
      if (desigRes.success && desigRes.data) {
        setDesignations(desigRes.data);
      }
    } catch (err) {
      setError(err.message || 'Failed to load catalog entries.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCatalogs();
  }, [loadCatalogs]);

  // --- Department Handlers ---
  const openAddDept = () => {
    setEditingDept(null);
    setDeptName('');
    setDeptType('DEPARTMENT');
    setDeptDescription('');
    setShowDeptModal(true);
  };

  const openEditDept = (dept) => {
    setEditingDept(dept);
    setDeptName(dept.name || '');
    setDeptType(dept.type || 'DEPARTMENT');
    setDeptDescription(dept.description || '');
    setShowDeptModal(true);
  };

  const handleSaveDept = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    if (!deptName.trim()) {
      setError('Department or Club name is required.');
      return;
    }

    setModalLoading(true);
    try {
      const payload = {
        name: deptName.trim(),
        type: deptType || 'DEPARTMENT',
        description: deptDescription.trim() || null
      };

      if (editingDept) {
        const res = await api.updateDepartment(editingDept.id, payload);
        if (res.success) {
          setSuccess(`Department "${deptName.trim()}" updated.`);
          setShowDeptModal(false);
          await loadCatalogs();
        }
      } else {
        const res = await api.createDepartment(payload);
        if (res.success) {
          setSuccess(`"${deptName.trim()}" added to department catalog.`);
          setShowDeptModal(false);
          await loadCatalogs();
        }
      }
    } catch (err) {
      setError(err.message || 'Failed to save department.');
    } finally {
      setModalLoading(false);
    }
  };

  const handleToggleDeptActive = async (dept) => {
    setError('');
    setSuccess('');
    try {
      const res = await api.toggleActiveDepartment(dept.id);
      if (res.success && res.data) {
        setDepartments(prev => prev.map(d => (d.id === dept.id ? res.data : d)));
        const activeNow = res.data.isActive ?? res.data.active;
        setSuccess(`"${dept.name}" is now ${activeNow ? 'Active' : 'Deactivated'}.`);
      }
    } catch (err) {
      setError(err.message || 'Failed to update department status.');
    }
  };

  // --- Designation Handlers ---
  const openAddDesig = () => {
    setEditingDesig(null);
    setDesigTitle('');
    setDesigDescription('');
    setShowDesigModal(true);
  };

  const openEditDesig = (desig) => {
    setEditingDesig(desig);
    setDesigTitle(desig.title || '');
    setDesigDescription(desig.description || '');
    setShowDesigModal(true);
  };

  const handleSaveDesig = async (e) => {
    e.preventDefault();
    setError('');
    setSuccess('');

    if (!desigTitle.trim()) {
      setError('Designation title is required.');
      return;
    }

    setModalLoading(true);
    try {
      const payload = {
        title: desigTitle.trim(),
        description: desigDescription.trim() || null
      };

      if (editingDesig) {
        const res = await api.updateDesignation(editingDesig.id, payload);
        if (res.success) {
          setSuccess(`Designation "${desigTitle.trim()}" updated.`);
          setShowDesigModal(false);
          await loadCatalogs();
        }
      } else {
        const res = await api.createDesignation(payload);
        if (res.success) {
          setSuccess(`Designation "${desigTitle.trim()}" added.`);
          setShowDesigModal(false);
          await loadCatalogs();
        }
      }
    } catch (err) {
      setError(err.message || 'Failed to save designation.');
    } finally {
      setModalLoading(false);
    }
  };

  const handleToggleDesigActive = async (desig) => {
    setError('');
    setSuccess('');
    try {
      const res = await api.toggleActiveDesignation(desig.id);
      if (res.success && res.data) {
        setDesignations(prev => prev.map(d => (d.id === desig.id ? res.data : d)));
        setSuccess(`"${desig.title}" is now ${res.data.active ? 'Active' : 'Deactivated'}.`);
      }
    } catch (err) {
      setError(err.message || 'Failed to update designation status.');
    }
  };

  // --- Reorder (persisted across entire site) ---
  const persistOrder = async (kind, nextList, prevList) => {
    const isDept = kind === 'DEPARTMENT';
    if (isDept) {
      setDepartments(nextList);
    } else {
      setDesignations(nextList);
    }

    setReordering(true);
    setError('');
    setSuccess('');
    try {
      const orderedIds = nextList.map(item => item.id);
      const res = isDept
        ? await api.reorderDepartments(orderedIds)
        : await api.reorderDesignations(orderedIds);
      if (res.success && Array.isArray(res.data)) {
        if (isDept) setDepartments(res.data);
        else setDesignations(res.data);
      }
      setSuccess(
        `${isDept ? 'Department' : 'Designation'} display order updated. All forms and dropdowns across the portal now follow this order.`
      );
    } catch (err) {
      if (isDept) setDepartments(prevList);
      else setDesignations(prevList);
      setError(err.message || 'Failed to update display order.');
    } finally {
      setReordering(false);
    }
  };

  const handleMoveOrder = async (kind, index, delta) => {
    if (searchQuery.trim() || reordering) return;
    const source = kind === 'DEPARTMENT' ? departments : designations;
    const targetIdx = index + delta;
    if (index < 0 || targetIdx < 0 || targetIdx >= source.length) return;

    const next = [...source];
    const [moved] = next.splice(index, 1);
    next.splice(targetIdx, 0, moved);
    await persistOrder(kind, next, source);
  };

  const handleDropOrder = async (kind, targetId) => {
    if (searchQuery.trim() || reordering || !draggedItem || draggedItem.kind !== kind || draggedItem.id === targetId) {
      setDraggedItem(null);
      return;
    }
    const source = kind === 'DEPARTMENT' ? departments : designations;
    const fromIdx = source.findIndex(item => item.id === draggedItem.id);
    const toIdx = source.findIndex(item => item.id === targetId);
    setDraggedItem(null);
    if (fromIdx === -1 || toIdx === -1 || fromIdx === toIdx) return;

    const next = [...source];
    const [moved] = next.splice(fromIdx, 1);
    next.splice(toIdx, 0, moved);
    await persistOrder(kind, next, source);
  };

  // --- Safe Delete / Reassign ---
  const openDeleteModal = (kind, item) => {
    setError('');
    setSuccess('');
    setReassignToId('');
    setDeleteTarget({ kind, item });
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setError('');
    setSuccess('');
    setDeleting(true);

    const { kind, item } = deleteTarget;
    const isDept = kind === 'DEPARTMENT';
    const userCount = item.userCount || 0;
    const bookingCount = item.bookingCount || 0;
    const needsReassign = userCount > 0 || bookingCount > 0;

    try {
      if (needsReassign && !reassignToId) {
        setError(`Please choose a replacement ${isDept ? 'department' : 'designation'} to reassign referenced records.`);
        setDeleting(false);
        return;
      }

      if (isDept) {
        await api.deleteDepartment(item.id, needsReassign ? Number(reassignToId) : null);
        setSuccess(`Department "${item.name}" removed cleanly.`);
      } else {
        await api.deleteDesignation(item.id, needsReassign ? Number(reassignToId) : null);
        setSuccess(`Designation "${item.title}" removed cleanly.`);
      }
      setDeleteTarget(null);
      await loadCatalogs();
    } catch (err) {
      setError(err.message || 'Unable to delete record.');
    } finally {
      setDeleting(false);
    }
  };

  const q = searchQuery.toLowerCase();
  const filteredDepts = departments.filter(d =>
    !q || d.name.toLowerCase().includes(q) || (d.description && d.description.toLowerCase().includes(q))
  );
  const filteredDesigs = designations.filter(d =>
    !q || d.title.toLowerCase().includes(q) || (d.description && d.description.toLowerCase().includes(q))
  );

  const getTypeName = (t) => {
    switch (t) {
      case 'DEPARTMENT':
      case 'ACADEMIC_DEPARTMENT':
        return 'Academic Department';
      case 'CLUB':
      case 'STUDENT_CLUB':
        return 'Student Club / Society';
      case 'CELL':
      case 'INSTITUTIONAL_CELL':
        return 'Institutional Cell';
      case 'COMMITTEE':
        return 'Campus Committee';
      case 'OTHER':
      default:
        return 'Administrative Unit';
    }
  };

  const isDeptTab = activeTab === 'DEPARTMENTS';
  const replacementOptions = deleteTarget
    ? (deleteTarget.kind === 'DEPARTMENT'
        ? departments.filter(d => d.id !== deleteTarget.item.id && (d.isActive ?? d.active))
        : designations.filter(d => d.id !== deleteTarget.item.id && d.active))
    : [];

  return (
    <div className="admin-departments-page">
      <div className="page-header" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '1rem' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.25rem' }}>
            <span className="role-tag admin" style={{ background: '#fee2e2', color: 'var(--color-ksit-maroon)', border: '1px solid #fca5a5', fontWeight: 700 }}>
              KSIT ACADEMIC CATALOG
            </span>
            <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
          </div>
          <h1 className="page-title">Departments &amp; Designations Catalog</h1>
          <p className="page-subtitle">
            Dynamically manage active departments, clubs, cells, and faculty designations and their display order across all registration, profile, and booking forms.
          </p>
        </div>

        <div className="admin-header-actions">
          <button
            type="button"
            className="btn btn-primary"
            onClick={isDeptTab ? openAddDept : openAddDesig}
          >
            <Plus size={16} />
            <span>{isDeptTab ? 'Add Department / Club' : 'Add Designation'}</span>
          </button>
        </div>
      </div>

      {success && (
        <div className="alert alert-success" style={{ marginBottom: '1.25rem' }}>
          <CheckCircle2 size={18} />
          <span>{success}</span>
        </div>
      )}

      {error && !deleteTarget && !showDeptModal && !showDesigModal && (
        <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
          <AlertCircle size={18} />
          <span>{error}</span>
        </div>
      )}

      {/* Category Switch Tabs */}
      <div className="bookings-tabs-bar" style={{ marginBottom: '1.25rem' }}>
        <button
          type="button"
          className={`tab-btn ${isDeptTab ? 'active' : ''}`}
          onClick={() => {
            setActiveTab('DEPARTMENTS');
            setSearchQuery('');
          }}
        >
          Departments &amp; Cells ({departments.length})
        </button>
        <button
          type="button"
          className={`tab-btn ${!isDeptTab ? 'active' : ''}`}
          onClick={() => {
            setActiveTab('DESIGNATIONS');
            setSearchQuery('');
          }}
        >
          Faculty Designations ({designations.length})
        </button>
      </div>

      {/* Search Bar */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '1.25rem', gap: '1rem', flexWrap: 'wrap' }}>
        <div style={{ fontSize: '0.875rem', color: 'var(--color-text-secondary)' }}>
          Showing <strong>{isDeptTab ? filteredDepts.length : filteredDesigs.length}</strong> of{' '}
          <strong>{isDeptTab ? departments.length : designations.length}</strong>{' '}
          {isDeptTab ? 'department entries' : 'designations'}
          {searchQuery.trim() && (
            <span style={{ marginLeft: '0.5rem', color: 'var(--color-text-muted)' }}>
              (Clear search to reorder items)
            </span>
          )}
        </div>

        <div style={{ position: 'relative', width: '280px' }}>
          <Search size={16} style={{ position: 'absolute', left: '0.75rem', top: '50%', transform: 'translateY(-50%)', color: 'var(--color-text-muted)' }} />
          <input
            type="text"
            className="form-control"
            placeholder={isDeptTab ? 'Search departments by name...' : 'Search designations by title...'}
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            style={{ paddingLeft: '2.25rem', width: '100%' }}
          />
        </div>
      </div>

      {loading ? (
        <div className="empty-state">
          <p>Loading catalog from database...</p>
        </div>
      ) : isDeptTab ? (
        departments.length === 0 ? (
          <div className="empty-state">
            <Layers className="empty-state-icon" />
            <h3 className="empty-state-title">No Departments Configured</h3>
            <p className="empty-state-desc">
              The departments table is empty. Add academic departments (e.g. CSE, ECE, Mechanical) or campus clubs so faculty can select them during registration and bookings.
            </p>
            <button type="button" className="btn btn-primary" onClick={openAddDept}>
              <Plus size={16} />
              <span>Add First Department</span>
            </button>
          </div>
        ) : (
          <div className="table-responsive">
            <table className="admin-table">
              <thead>
                <tr>
                  <th style={{ width: '115px' }}>Order</th>
                  <th>Department / Cell Name</th>
                  <th>Classification</th>
                  <th>References</th>
                  <th>Status</th>
                  <th style={{ textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredDepts.map((dept, idx) => {
                  const isActive = dept.isActive ?? dept.active;
                  const totalRefs = (dept.userCount || 0) + (dept.bookingCount || 0);
                  const canReorder = !searchQuery.trim() && !reordering;
                  const displayPos = canReorder ? idx + 1 : departments.findIndex(d => d.id === dept.id) + 1;
                  return (
                    <tr
                      key={dept.id}
                      draggable={canReorder}
                      onDragStart={() => canReorder && setDraggedItem({ kind: 'DEPARTMENT', id: dept.id })}
                      onDragOver={(e) => {
                        if (canReorder && draggedItem?.kind === 'DEPARTMENT') e.preventDefault();
                      }}
                      onDrop={(e) => {
                        e.preventDefault();
                        handleDropOrder('DEPARTMENT', dept.id);
                      }}
                      onDragEnd={() => setDraggedItem(null)}
                      style={{
                        opacity: draggedItem?.kind === 'DEPARTMENT' && draggedItem?.id === dept.id
                          ? 0.45
                          : (isActive ? 1 : 0.65)
                      }}
                    >
                      <td>
                        <div style={{ display: 'inline-flex', alignItems: 'center', gap: '0.25rem' }}>
                          <GripVertical
                            size={14}
                            style={{
                              color: canReorder ? 'var(--color-text-muted)' : 'var(--color-border-subtle)',
                              cursor: canReorder ? 'grab' : 'default',
                              flexShrink: 0
                            }}
                          />
                          <span style={{ fontSize: '0.8rem', fontWeight: 700, minWidth: '1.6rem', color: 'var(--color-text-secondary)' }}>
                            #{displayPos}
                          </span>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            style={{ padding: '0.22rem 0.35rem' }}
                            disabled={!canReorder || idx === 0}
                            onClick={() => handleMoveOrder('DEPARTMENT', idx, -1)}
                            title={searchQuery.trim() ? 'Clear search to reorder' : 'Move up'}
                            aria-label={`Move ${dept.name} up`}
                          >
                            <ArrowUp size={13} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            style={{ padding: '0.22rem 0.35rem' }}
                            disabled={!canReorder || idx === filteredDepts.length - 1}
                            onClick={() => handleMoveOrder('DEPARTMENT', idx, 1)}
                            title={searchQuery.trim() ? 'Clear search to reorder' : 'Move down'}
                            aria-label={`Move ${dept.name} down`}
                          >
                            <ArrowDown size={13} />
                          </button>
                        </div>
                      </td>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                          <Building2 size={15} style={{ color: 'var(--color-primary)', flexShrink: 0 }} />
                          <div>
                            <strong style={{ color: 'var(--color-text-main)' }}>{dept.name}</strong>
                            {dept.description && (
                              <div className="table-cell-sub">{dept.description}</div>
                            )}
                          </div>
                        </div>
                      </td>
                      <td>
                        <span className="amenity-chip">{getTypeName(dept.type)}</span>
                      </td>
                      <td>
                        <span style={{ fontSize: '0.84rem', color: totalRefs > 0 ? 'var(--color-text-main)' : 'var(--color-text-muted)' }}>
                          {dept.userCount || 0} faculty • {dept.bookingCount || 0} bookings
                        </span>
                      </td>
                      <td>
                        <span className={`status-badge ${isActive ? 'confirmed' : 'cancelled'}`}>
                          {isActive ? 'Active' : 'Deactivated'}
                        </span>
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div style={{ display: 'flex', gap: '0.4rem', justifyContent: 'flex-end' }}>
                          <button
                            type="button"
                            className="btn btn-secondary btn-sm"
                            onClick={() => openEditDept(dept)}
                            title="Edit department"
                            aria-label={`Edit ${dept.name}`}
                          >
                            <Edit size={14} />
                          </button>
                          <button
                            type="button"
                            className={`btn btn-sm ${isActive ? 'btn-secondary' : 'btn-primary'}`}
                            onClick={() => handleToggleDeptActive(dept)}
                            title={isActive ? 'Deactivate' : 'Activate'}
                            aria-label={isActive ? `Deactivate ${dept.name}` : `Activate ${dept.name}`}
                          >
                            <Power size={14} />
                          </button>
                          <button
                            type="button"
                            className="btn btn-outline-danger btn-sm"
                            onClick={() => openDeleteModal('DEPARTMENT', dept)}
                            title={totalRefs > 0 ? 'Reassign & Delete' : 'Delete department'}
                            aria-label={`Delete ${dept.name}`}
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )
      ) : designations.length === 0 ? (
        <div className="empty-state">
          <Award className="empty-state-icon" />
          <h3 className="empty-state-title">No Designations Configured</h3>
          <p className="empty-state-desc">
            The designations table is empty. Add institutional designations (e.g. Professor, Associate Professor, Assistant Professor, HOD) for faculty registration and profiles.
          </p>
          <button type="button" className="btn btn-primary" onClick={openAddDesig}>
            <Plus size={16} />
            <span>Add First Designation</span>
          </button>
        </div>
      ) : (
        <div className="table-responsive">
          <table className="admin-table">
            <thead>
              <tr>
                <th style={{ width: '115px' }}>Order</th>
                <th>Designation Title</th>
                <th>Description</th>
                <th>Faculty Using</th>
                <th>Status</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredDesigs.map((desig, idx) => {
                const isActive = Boolean(desig.active);
                const refs = desig.userCount || 0;
                const canReorder = !searchQuery.trim() && !reordering;
                const displayPos = canReorder ? idx + 1 : designations.findIndex(d => d.id === desig.id) + 1;
                return (
                  <tr
                    key={desig.id}
                    draggable={canReorder}
                    onDragStart={() => canReorder && setDraggedItem({ kind: 'DESIGNATION', id: desig.id })}
                    onDragOver={(e) => {
                      if (canReorder && draggedItem?.kind === 'DESIGNATION') e.preventDefault();
                    }}
                    onDrop={(e) => {
                      e.preventDefault();
                      handleDropOrder('DESIGNATION', desig.id);
                    }}
                    onDragEnd={() => setDraggedItem(null)}
                    style={{
                      opacity: draggedItem?.kind === 'DESIGNATION' && draggedItem?.id === desig.id
                        ? 0.45
                        : (isActive ? 1 : 0.65)
                    }}
                  >
                    <td>
                      <div style={{ display: 'inline-flex', alignItems: 'center', gap: '0.25rem' }}>
                        <GripVertical
                          size={14}
                          style={{
                            color: canReorder ? 'var(--color-text-muted)' : 'var(--color-border-subtle)',
                            cursor: canReorder ? 'grab' : 'default',
                            flexShrink: 0
                          }}
                        />
                        <span style={{ fontSize: '0.8rem', fontWeight: 700, minWidth: '1.6rem', color: 'var(--color-text-secondary)' }}>
                          #{displayPos}
                        </span>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          style={{ padding: '0.22rem 0.35rem' }}
                          disabled={!canReorder || idx === 0}
                          onClick={() => handleMoveOrder('DESIGNATION', idx, -1)}
                          title={searchQuery.trim() ? 'Clear search to reorder' : 'Move up'}
                          aria-label={`Move ${desig.title} up`}
                        >
                          <ArrowUp size={13} />
                        </button>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          style={{ padding: '0.22rem 0.35rem' }}
                          disabled={!canReorder || idx === filteredDesigs.length - 1}
                          onClick={() => handleMoveOrder('DESIGNATION', idx, 1)}
                          title={searchQuery.trim() ? 'Clear search to reorder' : 'Move down'}
                          aria-label={`Move ${desig.title} down`}
                        >
                          <ArrowDown size={13} />
                        </button>
                      </div>
                    </td>
                    <td>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <Award size={15} style={{ color: 'var(--color-primary)', flexShrink: 0 }} />
                        <strong style={{ color: 'var(--color-text-main)' }}>{desig.title}</strong>
                      </div>
                    </td>
                    <td>
                      <span style={{ fontSize: '0.85rem', color: 'var(--color-text-secondary)' }}>
                        {desig.description || '—'}
                      </span>
                    </td>
                    <td>
                      <span style={{ fontSize: '0.84rem', color: refs > 0 ? 'var(--color-text-main)' : 'var(--color-text-muted)' }}>
                        {refs} {refs === 1 ? 'account' : 'accounts'}
                      </span>
                    </td>
                    <td>
                      <span className={`status-badge ${isActive ? 'confirmed' : 'cancelled'}`}>
                        {isActive ? 'Active' : 'Deactivated'}
                      </span>
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      <div style={{ display: 'flex', gap: '0.4rem', justifyContent: 'flex-end' }}>
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          onClick={() => openEditDesig(desig)}
                          title="Edit designation"
                          aria-label={`Edit ${desig.title}`}
                        >
                          <Edit size={14} />
                        </button>
                        <button
                          type="button"
                          className={`btn btn-sm ${isActive ? 'btn-secondary' : 'btn-primary'}`}
                          onClick={() => handleToggleDesigActive(desig)}
                          title={isActive ? 'Deactivate' : 'Activate'}
                          aria-label={isActive ? `Deactivate ${desig.title}` : `Activate ${desig.title}`}
                        >
                          <Power size={14} />
                        </button>
                        <button
                          type="button"
                          className="btn btn-outline-danger btn-sm"
                          onClick={() => openDeleteModal('DESIGNATION', desig)}
                          title={refs > 0 ? 'Reassign & Delete' : 'Delete designation'}
                          aria-label={`Delete ${desig.title}`}
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {/* Add / Edit Department Modal */}
      {showDeptModal && (
        <div className="modal-overlay" onClick={() => !modalLoading && setShowDeptModal(false)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '480px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <Layers size={18} style={{ color: 'var(--color-primary)' }} />
                <h3 className="modal-title">
                  {editingDept ? `Edit Entry: ${editingDept.name}` : 'Add Department or Club'}
                </h3>
              </div>
              <button type="button" className="btn-close" onClick={() => setShowDeptModal(false)} disabled={modalLoading}>
                <X size={18} />
              </button>
            </div>

            <form ref={deptFormRef} onKeyDown={handleDeptKeyDown} onSubmit={handleSaveDept}>
              <div className="modal-body">
                {error && (
                  <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                    <AlertCircle size={16} />
                    <span>{error}</span>
                  </div>
                )}

                <div className="form-group">
                  <FormFieldLabel required>Classification Type</FormFieldLabel>
                  <select
                    className="form-control"
                    value={deptType}
                    onChange={(e) => setDeptType(e.target.value)}
                    required
                  >
                    <option value="DEPARTMENT">Academic Department</option>
                    <option value="CLUB">Student Club / Society</option>
                    <option value="CELL">Institutional Cell (Placement, IQAC, etc.)</option>
                    <option value="COMMITTEE">Campus Committee</option>
                    <option value="OTHER">Other Administrative Unit</option>
                  </select>
                </div>

                <div className="form-group">
                  <FormFieldLabel required>Full Entity Name</FormFieldLabel>
                  <input
                    type="text"
                    className="form-control"
                    placeholder="e.g. Computer Science & Engineering"
                    value={deptName}
                    onChange={(e) => setDeptName(e.target.value)}
                    required
                  />
                </div>

                <div className="form-group">
                  <FormFieldLabel optional>Description</FormFieldLabel>
                  <textarea
                    className="form-control"
                    rows={2}
                    placeholder="Short description or notes"
                    value={deptDescription}
                    onChange={(e) => setDeptDescription(e.target.value)}
                  />
                </div>
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setShowDeptModal(false)}
                  disabled={modalLoading}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary btn-sm"
                  disabled={modalLoading}
                >
                  <span>{modalLoading ? 'Saving...' : (editingDept ? 'Update' : 'Add to Catalog')}</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Add / Edit Designation Modal */}
      {showDesigModal && (
        <div className="modal-overlay" onClick={() => !modalLoading && setShowDesigModal(false)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '480px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <Award size={18} style={{ color: 'var(--color-primary)' }} />
                <h3 className="modal-title">
                  {editingDesig ? `Edit Designation: ${editingDesig.title}` : 'Add Designation'}
                </h3>
              </div>
              <button type="button" className="btn-close" onClick={() => setShowDesigModal(false)} disabled={modalLoading}>
                <X size={18} />
              </button>
            </div>

            <form ref={desigFormRef} onKeyDown={handleDesigKeyDown} onSubmit={handleSaveDesig}>
              <div className="modal-body">
                {error && (
                  <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                    <AlertCircle size={16} />
                    <span>{error}</span>
                  </div>
                )}

                <div className="form-group">
                  <FormFieldLabel required>Designation Title</FormFieldLabel>
                  <input
                    type="text"
                    className="form-control"
                    placeholder="e.g. Associate Professor"
                    value={desigTitle}
                    onChange={(e) => setDesigTitle(e.target.value)}
                    required
                  />
                </div>

                <div className="form-group">
                  <FormFieldLabel optional>Description</FormFieldLabel>
                  <textarea
                    className="form-control"
                    rows={2}
                    placeholder="Role responsibilities or scope"
                    value={desigDescription}
                    onChange={(e) => setDesigDescription(e.target.value)}
                  />
                </div>
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => setShowDesigModal(false)}
                  disabled={modalLoading}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary btn-sm"
                  disabled={modalLoading}
                >
                  <span>{modalLoading ? 'Saving...' : (editingDesig ? 'Update Designation' : 'Add Designation')}</span>
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Delete / Safe Reassign Modal */}
      {deleteTarget && (
        <div className="modal-overlay" onClick={() => !deleting && setDeleteTarget(null)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '480px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: 'var(--color-danger)' }}>
                <AlertTriangle size={20} />
                <h3 className="modal-title" style={{ color: 'var(--color-danger)' }}>
                  {deleteTarget.kind === 'DEPARTMENT' ? 'Delete Department' : 'Delete Designation'}
                </h3>
              </div>
              <button type="button" className="btn-close" onClick={() => setDeleteTarget(null)} disabled={deleting}>
                <X size={18} />
              </button>
            </div>

            <div className="modal-body">
              {error && (
                <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                  <AlertCircle size={16} />
                  <span>{error}</span>
                </div>
              )}

              {(deleteTarget.item.userCount > 0 || deleteTarget.item.bookingCount > 0) ? (
                <>
                  <div className="alert alert-warning" style={{ marginBottom: '1rem', fontSize: '0.88rem' }}>
                    <AlertTriangle size={16} style={{ flexShrink: 0 }} />
                    <span>
                      <strong>&ldquo;{deleteTarget.kind === 'DEPARTMENT' ? deleteTarget.item.name : deleteTarget.item.title}&rdquo;</strong> is currently referenced by{' '}
                      <strong>{deleteTarget.item.userCount || 0}</strong> faculty/user account(s)
                      {deleteTarget.kind === 'DEPARTMENT' ? <> and <strong>{deleteTarget.item.bookingCount || 0}</strong> booking(s)</> : null}.
                      Direct deletion is blocked unless you reassign those records to an active replacement below (or deactivate instead).
                    </span>
                  </div>

                  {replacementOptions.length > 0 ? (
                    <div className="form-group">
                      <FormFieldLabel required>
                        Reassign Affected Records To
                      </FormFieldLabel>
                      <select
                        className="form-control"
                        value={reassignToId}
                        onChange={(e) => setReassignToId(e.target.value)}
                      >
                        <option value="">
                          Select active {deleteTarget.kind === 'DEPARTMENT' ? 'department' : 'designation'}...
                        </option>
                        {replacementOptions.map(opt => (
                          <option key={opt.id} value={opt.id}>
                            {deleteTarget.kind === 'DEPARTMENT' ? opt.name : opt.title}
                          </option>
                        ))}
                      </select>
                    </div>
                  ) : (
                    <p style={{ fontSize: '0.88rem', color: 'var(--color-text-secondary)' }}>
                      No other active {deleteTarget.kind === 'DEPARTMENT' ? 'departments' : 'designations'} are available to reassign to. Please create another active entry first or deactivate this entry instead.
                    </p>
                  )}
                </>
              ) : (
                <p style={{ fontSize: '0.92rem', color: 'var(--color-text-secondary)', lineHeight: 1.55 }}>
                  Are you sure you want to permanently remove <strong>&ldquo;{deleteTarget.kind === 'DEPARTMENT' ? deleteTarget.item.name : deleteTarget.item.title}&rdquo;</strong>? No faculty accounts or bookings currently reference this entry.
                </p>
              )}
            </div>

            <div className="modal-footer">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setDeleteTarget(null)}
                disabled={deleting}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-danger btn-sm"
                onClick={handleConfirmDelete}
                disabled={
                  deleting ||
                  ((deleteTarget.item.userCount > 0 || deleteTarget.item.bookingCount > 0) && !reassignToId)
                }
              >
                {deleting
                  ? 'Deleting...'
                  : (deleteTarget.item.userCount > 0 || deleteTarget.item.bookingCount > 0)
                    ? 'Reassign & Delete'
                    : 'Delete Permanently'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
