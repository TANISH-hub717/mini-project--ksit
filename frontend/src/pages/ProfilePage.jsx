import React, { useState, useEffect } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import { auth, firebaseAuthService } from '../config/firebase';
import PasswordField from '../components/PasswordField';
import PasswordInfoButton from '../components/PasswordInfoButton';
import PasswordRequirementsChecklist from '../components/PasswordRequirementsChecklist';
import AdminRoleTransferCard from '../components/AdminRoleTransferCard';
import { evaluatePasswordPolicy, getPasswordValidationError } from '../utils/passwordPolicy';
import InlineDepartmentModal from '../components/InlineDepartmentModal';
import InlineDesignationModal from '../components/InlineDesignationModal';
import FormFieldLabel from '../components/FormFieldLabel';
import { useFormEnterNavigation } from '../utils/formNavigation';
import {
  User as UserIcon,
  Mail,
  Phone,
  IdCard,
  Lock,
  CheckCircle2,
  AlertCircle,
  Save,
  Trash2,
  AlertTriangle,
  Plus,
  Shield,
  ShieldCheck,
  RefreshCw,
  HelpCircle
} from 'lucide-react';

export default function ProfilePage() {
  const { user, updateProfile, changePassword, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  useEffect(() => {
    if (location.hash === '#transfer-admin') {
      const target = document.getElementById('transfer-admin');
      if (target) {
        target.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }
  }, [location.hash]);

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [phone, setPhone] = useState(user?.phone || '');
  const [staffId, setStaffId] = useState(user?.staffId || '');
  const [designation, setDesignation] = useState(user?.designation || '');
  const [department, setDepartment] = useState(user?.department || '');

  const [departments, setDepartments] = useState([]);
  const [designations, setDesignations] = useState([]);
  const [showDeptModal, setShowDeptModal] = useState(false);
  const [showDesigModal, setShowDesigModal] = useState(false);

  // Change Password state
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [savingProfile, setSavingProfile] = useState(false);
  const [profileSuccess, setProfileSuccess] = useState('');
  const [profileError, setProfileError] = useState('');

  const [savingPassword, setSavingPassword] = useState(false);
  const [passwordSuccess, setPasswordSuccess] = useState('');
  const [passwordError, setPasswordError] = useState('');
  const [otpSent, setOtpSent] = useState(false);
  const [otpVerified, setOtpVerified] = useState(false);
  const [sendingOtp, setSendingOtp] = useState(false);
  const [verifyingOtp, setVerifyingOtp] = useState(false);
  const [otpCode, setOtpCode] = useState('');
  const [otpError, setOtpError] = useState('');
  const [otpCooldown, setOtpCooldown] = useState(0);
  const [otpMailDelivered, setOtpMailDelivered] = useState(true);
  const [otpSmtpConfigured, setOtpSmtpConfigured] = useState(true);
  const { formRef: profileFormRef, handleKeyDown: handleProfileKeyDown } = useFormEnterNavigation();
  const { formRef: passwordFormRef, handleKeyDown: handlePasswordKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (otpCooldown <= 0) return;
    const id = setTimeout(() => setOtpCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearTimeout(id);
  }, [otpCooldown]);

  // Forgot password flow from profile
  const [resetSending, setResetSending] = useState(false);
  const [resetSuccess, setResetSuccess] = useState('');
  const [resetError, setResetError] = useState('');

  // Delete Account Modal state
  const [showDeleteModal, setShowDeleteModal] = useState(false);
  const [deleteConfirmationText, setDeleteConfirmationText] = useState('');
  const [deletingAccount, setDeletingAccount] = useState(false);
  const [deleteError, setDeleteError] = useState('');

  // Check if current user logged in with Google provider or has not configured a local password yet
  const isGoogleAccount = auth?.currentUser?.providerData?.some(p => p.providerId === 'google.com');
  const needsInitialPasswordSetup = user?.passwordConfigured === false;

  useEffect(() => {
    api.getDepartments().then(res => {
      if (res.success && res.data) {
        setDepartments(res.data);
      }
    }).catch(() => { });

    api.getDesignations().then(res => {
      if (res.success && res.data) {
        setDesignations(res.data);
      }
    }).catch(() => { });
  }, []);

  const handleUpdateProfile = async (e) => {
    e.preventDefault();
    setProfileError('');
    setProfileSuccess('');

    if (!fullName.trim()) {
      setProfileError('Full Name is required.');
      return;
    }

    const phoneDigits = phone.replace(/\D/g, '');
    if (!phone.trim() || phoneDigits.length < 10) {
      setProfileError('Please enter a valid 10-digit contact number.');
      return;
    }

    setSavingProfile(true);
    try {
      await updateProfile({
        fullName: fullName.trim(),
        staffId: staffId.trim() ? staffId.trim() : null, // Optional
        department: department.trim() || null,
        designation: designation.trim() || null,
        phone: phone.trim() || null
      });
      setProfileSuccess('Profile details updated successfully.');
    } catch (err) {
      setProfileError(err.message || 'Failed to update profile.');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    setPasswordError('');
    setPasswordSuccess('');

    if ((!needsInitialPasswordSetup && !currentPassword) || !newPassword) {
      setPasswordError('Please fill in all password fields.');
      return;
    }

    const policyErr = getPasswordValidationError(newPassword);
    if (policyErr) {
      setPasswordError(policyErr);
      return;
    }

    if (newPassword !== confirmPassword) {
      setPasswordError('New passwords do not match.');
      return;
    }

    if (!otpVerified) {
      setPasswordError('Please send and verify the 6-digit email verification code first.');
      return;
    }

    setSavingPassword(true);
    try {
      // 1. Update backend password
      await changePassword(currentPassword, newPassword, otpCode.trim());

      // 2. Also update Firebase password if user is logged into Firebase
      try {
        await firebaseAuthService.updateUserPassword(newPassword);
      } catch (fbErr) {
        console.info('Firebase password update status:', fbErr.message);
      }

      setPasswordSuccess('Password updated successfully.');
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setOtpSent(false);
      setOtpVerified(false);
      setOtpCode('');
      setOtpError('');
    } catch (err) {
      const msg = err.message || 'Failed to update password. Please check your current password.';
      if (msg.toLowerCase().includes('incorrect current password') && auth?.currentUser) {
        setPasswordError(
          'Incorrect current local password. If you previously reset your password via Email Reset Link, use "Email Reset Link" below to manage your Firebase password.'
        );
      } else {
        setPasswordError(msg);
      }
    } finally {
      setSavingPassword(false);
    }
  };

  const handleSendPasswordOtp = async () => {
    if (otpCooldown > 0 || sendingOtp) return;
    setPasswordError('');
    setPasswordSuccess('');
    setOtpError('');
    setSendingOtp(true);
    try {
      const res = await api.sendPasswordChangeCode();
      setOtpMailDelivered(Boolean(res.data?.mailDelivered));
      setOtpSmtpConfigured(Boolean(res.data?.smtpConfigured ?? res.data?.mailDelivered));
      setOtpCooldown(res.data?.resendCooldownSeconds || 60);
      setOtpCode('');
      setOtpVerified(false);
      setOtpSent(true);
    } catch (err) {
      setOtpError(err.message || 'Could not send verification code.');
    } finally {
      setSendingOtp(false);
    }
  };

  const handleVerifyPasswordOtp = async () => {
    const clean = otpCode.trim();
    if (!/^\d{6}$/.test(clean)) {
      setOtpError('Please enter the 6-digit verification code.');
      return;
    }
    setOtpError('');
    setVerifyingOtp(true);
    try {
      await api.verifyPasswordChangeCode({ code: clean });
      setOtpVerified(true);
    } catch (err) {
      setOtpError(err.message || 'Invalid verification code.');
    } finally {
      setVerifyingOtp(false);
    }
  };

  const handleSendResetEmail = async () => {
    if (!user?.email) return;
    setResetSending(true);
    setResetSuccess('');
    setResetError('');
    try {
      await firebaseAuthService.sendPasswordReset(user.email);
      setResetSuccess(`Password reset instructions have been dispatched to ${user.email}. Check your inbox.`);
    } catch (err) {
      setResetError(err.message || 'Unable to send password reset email at this time.');
    } finally {
      setResetSending(false);
    }
  };

  const handleDeleteAccount = async () => {
    if (deleteConfirmationText !== 'DELETE') {
      setDeleteError('Please type DELETE in capital letters to confirm.');
      return;
    }

    setDeletingAccount(true);
    setDeleteError('');
    try {
      // 1. Delete/deactivate backend profile and cancel pending bookings
      await api.deleteAccount();

      // 2. Delete Firebase account if logged in
      try {
        await firebaseAuthService.deleteCurrentUser();
      } catch (fbErr) {
        console.info('Firebase account deletion info:', fbErr.message);
      }

      // 3. Clear session and redirect
      logout();
      navigate('/', { replace: true });
    } catch (err) {
      setDeleteError(err.message || 'Failed to delete account. Please contact the administrator.');
      setDeletingAccount(false);
    }
  };

  return (
    <div className="profile-page">
      <div className="page-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', marginBottom: '0.35rem' }}>
          <span className="role-tag user" style={{ background: 'var(--color-primary-light)', color: 'var(--color-ksit-navy)', fontWeight: 700 }}>
            KSIT FACULTY IDENTITY
          </span>
          <span style={{ fontSize: '0.75rem', color: 'var(--color-text-muted)' }}>• K.S. Institute of Technology</span>
        </div>
        <h1 className="page-title">Account & Profile Settings</h1>
        <p className="page-subtitle">Manage your institutional credentials, department affiliation, and access security at KSIT.</p>
      </div>

      <div className="profile-layout-grid">
        {/* Profile Details Card */}
        <div className="form-card">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '1.25rem' }}>
            <UserIcon size={20} style={{ color: 'var(--color-primary)' }} />
            <h3 className="form-card-title" style={{ margin: 0 }}>Profile Information</h3>
          </div>

          {profileSuccess && (
            <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
              <CheckCircle2 size={16} />
              <span>{profileSuccess}</span>
            </div>
          )}

          {profileError && (
            <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
              <AlertCircle size={16} />
              <span>{profileError}</span>
            </div>
          )}

          <form ref={profileFormRef} onKeyDown={handleProfileKeyDown} onSubmit={handleUpdateProfile}>
            {/* College Email (Read-Only) */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <label className="form-label">College Email Address (Immutable)</label>
              <div className="input-with-icon">
                <Mail size={16} className="input-icon" />
                <input
                  type="email"
                  className="form-control"
                  value={user?.email || ''}
                  disabled
                  style={{ backgroundColor: 'var(--color-bg-subtle)', cursor: 'not-allowed' }}
                />
              </div>
            </div>

            {/* Role & Staff ID Overview */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <label className="form-label">Assigned Institutional Role (Read-Only)</label>
              <div style={{ display: 'flex', gap: '0.75rem', alignItems: 'center' }}>
                <span className={`role-tag ${user?.role === 'ROLE_ADMIN' ? 'admin' : 'user'}`}>
                  {user?.role === 'ROLE_ADMIN' ? 'Administrator' : 'Faculty Member'}
                </span>
                <span style={{ fontSize: '0.85rem', color: 'var(--color-text-muted)' }}>
                  {user?.isActive ? 'Status: Active Account' : 'Status: Inactive'}
                </span>
              </div>
            </div>

            {/* Full Name */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <FormFieldLabel required>Full Name</FormFieldLabel>
              <div className="input-with-icon">
                <UserIcon size={16} className="input-icon" />
                <input
                  type="text"
                  className="form-control"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  required
                />
              </div>
            </div>

            {/* Staff / Faculty ID (Optional) */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <FormFieldLabel optional>Staff / Faculty ID</FormFieldLabel>
              <div className="input-with-icon">
                <IdCard size={16} className="input-icon" />
                <input
                  type="text"
                  className="form-control"
                  placeholder="Optional"
                  value={staffId}
                  onChange={(e) => setStaffId(e.target.value)}
                />
              </div>
            </div>

            {/* Department (Populated dynamically from active database catalog) */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                <label className="form-label" style={{ marginBottom: 0 }}>Department</label>
                {user?.role === 'ROLE_ADMIN' && (
                  <button
                    type="button"
                    onClick={() => setShowDeptModal(true)}
                    style={{ background: 'none', border: 'none', color: 'var(--color-primary)', fontSize: '0.75rem', fontWeight: 600, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.2rem' }}
                  >
                    <Plus size={12} />
                    <span>Add New</span>
                  </button>
                )}
              </div>
              <select
                className="form-control"
                value={department}
                onChange={(e) => setDepartment(e.target.value)}
              >
                <option value="">Select Department...</option>
                {department && !departments.some(d => d.name === department) && (
                  <option value={department}>{department} (Inactive / Custom)</option>
                )}
                {departments.map(d => (
                  <option key={d.id} value={d.name}>
                    {d.name} {d.code ? `(${d.code})` : ''}
                  </option>
                ))}
              </select>
            </div>

            {/* Designation (Populated dynamically from active database catalog) */}
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                <label className="form-label" style={{ marginBottom: 0 }}>Designation</label>
                {user?.role === 'ROLE_ADMIN' && (
                  <button
                    type="button"
                    onClick={() => setShowDesigModal(true)}
                    style={{ background: 'none', border: 'none', color: 'var(--color-primary)', fontSize: '0.75rem', fontWeight: 600, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.2rem' }}
                  >
                    <Plus size={12} />
                    <span>Add New</span>
                  </button>
                )}
              </div>
              <select
                className="form-control"
                value={designation}
                onChange={(e) => setDesignation(e.target.value)}
              >
                <option value="">Select Designation...</option>
                {designation && !designations.some(d => d.title === designation) && (
                  <option value={designation}>{designation} (Inactive / Custom)</option>
                )}
                {designations.map(d => (
                  <option key={d.id} value={d.title}>
                    {d.title}
                  </option>
                ))}
              </select>
            </div>

            {/* Contact Phone */}
            <div className="form-group" style={{ marginBottom: '1.5rem' }}>
              <FormFieldLabel required>Contact Phone</FormFieldLabel>
              <div className="input-with-icon">
                <Phone size={16} className="input-icon" />
                <input
                  type="tel"
                  className="form-control"
                  placeholder="10-digit mobile number"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  required
                />
              </div>
              {phone.trim() && phone.replace(/\D/g, '').length < 10 && (
                <p className="password-mismatch-msg" role="alert">
                  Please enter a 10-digit mobile number.
                </p>
              )}
            </div>

            <button
              type="submit"
              className="btn btn-primary"
              disabled={savingProfile}
            >
              <Save size={16} />
              <span>{savingProfile ? 'Saving...' : 'Save Profile Changes'}</span>
            </button>
          </form>
        </div>

        {/* Security, Password & Account Management */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: '2rem' }}>
          {/* Password Management Card */}
          <div className="form-card">
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '1.25rem' }}>
              <Shield size={20} style={{ color: 'var(--color-primary)' }} />
              <h3 className="form-card-title" style={{ margin: 0 }}>Security & Password</h3>
            </div>

            {needsInitialPasswordSetup ? (
              <div className="alert alert-info" style={{ marginBottom: '1rem', fontSize: '0.84rem' }}>
                <CheckCircle2 size={18} style={{ flexShrink: 0 }} />
                <div>
                  <strong>Set Your Portal Password (First-Time Setup)</strong>
                  <p style={{ margin: '0.25rem 0 0' }}>
                    You registered via Google. Create a portal password below with email OTP verification so you can also sign in using your email and password.
                  </p>
                </div>
              </div>
            ) : (
              <div className="alert alert-info" style={{ marginBottom: '1rem', fontSize: '0.825rem' }}>
                <HelpCircle size={16} style={{ flexShrink: 0 }} />
                <span>
                  {isGoogleAccount
                    ? 'Your Google account also has a portal password configured. Verify your email with a 6-digit OTP below to update it.'
                    : <>Use the form below to change your local portal password. If you previously reset your password via <strong>Email Reset Link</strong>, use <strong>Email Reset Link</strong> below to manage your Firebase password.</>}
                </span>
              </div>
            )}

            {passwordSuccess && (
              <div className="alert alert-success" style={{ marginBottom: '1rem' }}>
                <CheckCircle2 size={16} />
                <span>{passwordSuccess}</span>
              </div>
            )}

            {passwordError && (
              <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                <AlertCircle size={16} />
                <span>{passwordError}</span>
              </div>
            )}

            <form ref={passwordFormRef} onKeyDown={handlePasswordKeyDown} onSubmit={handleChangePassword}>
              {!needsInitialPasswordSetup && (
                <div className="form-group" style={{ marginBottom: '1rem' }}>
                  <label className="form-label">Current Password *</label>
                  <PasswordField
                    value={currentPassword}
                    onChange={(e) => setCurrentPassword(e.target.value)}
                    placeholder="••••••••"
                    autoComplete="current-password"
                    required
                  />
                </div>
              )}

              <div className="form-group" style={{ marginBottom: '1rem' }}>
                <div className="password-label-row">
                  <label className="form-label">New Password *</label>
                  <PasswordInfoButton />
                </div>
                <PasswordField
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  placeholder="Enter your password"
                  autoComplete="new-password"
                  required
                />
                <PasswordRequirementsChecklist password={newPassword} />
              </div>

              <div className="form-group" style={{ marginBottom: '1.25rem' }}>
                <label className="form-label">Confirm New Password *</label>
                <PasswordField
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="Re-enter new password"
                  autoComplete="new-password"
                  required
                />
                {confirmPassword && newPassword !== confirmPassword && (
                  <p className="password-mismatch-msg" role="alert">
                    New passwords do not match.
                  </p>
                )}
              </div>

              <div className="form-group" style={{ marginBottom: '1.25rem' }}>
                <label className="form-label">Email Verification *</label>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
                  <span style={{ fontSize: '0.84rem', color: 'var(--color-text-secondary)' }}>
                    Code will be sent to <strong>{user?.email}</strong>
                  </span>
                  {!otpVerified && (
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      onClick={handleSendPasswordOtp}
                      disabled={sendingOtp || otpCooldown > 0}
                    >
                      {sendingOtp
                        ? 'Sending...'
                        : otpSent
                          ? (otpCooldown > 0 ? `Resend (${otpCooldown}s)` : 'Resend Code')
                          : 'Send Verification Code'}
                    </button>
                  )}
                </div>

                {otpError && (
                  <div className="alert alert-error" style={{ marginTop: '0.6rem', marginBottom: 0, padding: '0.55rem 0.75rem', fontSize: '0.84rem' }}>
                    <AlertCircle size={15} />
                    <span>{otpError}</span>
                  </div>
                )}

                {otpSent && !otpVerified && (
                  <div
                    style={{
                      marginTop: '0.7rem',
                      padding: '0.85rem 1rem',
                      borderRadius: '8px',
                      backgroundColor: '#f0f4ff',
                      border: '1px solid #c7d2fe'
                    }}
                  >
                    <div style={{ display: 'flex', alignItems: 'center', gap: '0.4rem', fontWeight: 700, fontSize: '0.88rem', color: 'var(--color-ksit-navy)', marginBottom: '0.3rem' }}>
                      <ShieldCheck size={16} />
                      <span>Enter Verification Code</span>
                    </div>
                    <p style={{ fontSize: '0.81rem', color: 'var(--color-text-secondary)', marginBottom: '0.6rem', lineHeight: 1.4 }}>
                      {otpMailDelivered
                        ? <>We sent a 6-digit code to <strong>{user?.email}</strong> (valid for 2 minutes).</>
                        : otpSmtpConfigured
                          ? <>SMTP is configured, but could not reach the mail server. Check your network connection or the Spring Boot backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>
                          : <>SMTP is not configured locally. Check the Spring Boot backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>}
                    </p>
                    <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
                      <input
                        id="profile-password-otp"
                        type="text"
                        inputMode="numeric"
                        maxLength={6}
                        className="form-control"
                        placeholder="6-digit OTP"
                        value={otpCode}
                        onChange={(e) => {
                          setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6));
                          if (otpError) setOtpError('');
                        }}
                        style={{ flex: '1 1 150px', maxWidth: '200px' }}
                      />
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={handleVerifyPasswordOtp}
                        disabled={verifyingOtp || !/^\d{6}$/.test(otpCode.trim())}
                      >
                        {verifyingOtp ? 'Verifying...' : 'Verify OTP'}
                      </button>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        disabled={otpCooldown > 0 || sendingOtp}
                        onClick={handleSendPasswordOtp}
                      >
                        <RefreshCw size={13} />
                        <span>{otpCooldown > 0 ? `${otpCooldown}s` : 'Resend'}</span>
                      </button>
                    </div>
                  </div>
                )}

                {otpVerified && (
                  <div
                    style={{
                      marginTop: '0.6rem',
                      padding: '0.55rem 0.85rem',
                      borderRadius: '8px',
                      backgroundColor: '#ecfdf5',
                      border: '1px solid #a7f3d0',
                      color: '#065f46',
                      display: 'flex',
                      alignItems: 'center',
                      gap: '0.45rem',
                      fontSize: '0.85rem',
                      fontWeight: 600
                    }}
                  >
                    <CheckCircle2 size={16} />
                    <span>Email verified ({user?.email})</span>
                  </div>
                )}
              </div>

              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '0.75rem' }}>
                <button
                  type="submit"
                  className="btn btn-secondary"
                  disabled={
                    savingPassword ||
                    (!needsInitialPasswordSetup && !currentPassword) ||
                    !otpVerified ||
                    !evaluatePasswordPolicy(newPassword).isValid ||
                    newPassword !== confirmPassword
                  }
                >
                  <Lock size={16} />
                  <span>
                    {savingPassword
                      ? 'Updating Password...'
                      : needsInitialPasswordSetup
                        ? 'Set Portal Password'
                        : 'Change Password'}
                  </span>
                </button>

                <button
                  type="button"
                  onClick={handleSendResetEmail}
                  disabled={resetSending}
                  className="auth-link"
                  style={{ background: 'none', border: 'none', cursor: 'pointer', fontSize: '0.85rem', display: 'flex', alignItems: 'center', gap: '0.3rem' }}
                >
                  <HelpCircle size={14} />
                  <span>{resetSending ? 'Sending reset link...' : 'Email Reset Link'}</span>
                </button>
              </div>

              {resetSuccess && (
                <div className="alert alert-success" style={{ marginTop: '1rem' }}>
                  <CheckCircle2 size={16} />
                  <span style={{ fontSize: '0.85rem' }}>{resetSuccess}</span>
                </div>
              )}

              {resetError && (
                <div className="alert alert-error" style={{ marginTop: '1rem' }}>
                  <AlertCircle size={16} />
                  <span style={{ fontSize: '0.85rem' }}>{resetError}</span>
                </div>
              )}
            </form>
          </div>

          {/* Admin Role Transfer (Visible to Admins Only) */}
          {user?.role === 'ROLE_ADMIN' && <AdminRoleTransferCard />}

          {/* Delete Account Card */}
          <div className="form-card" style={{ borderColor: 'rgba(239, 68, 68, 0.3)' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.75rem', color: 'var(--color-danger)' }}>
              <Trash2 size={20} />
              <h3 className="form-card-title" style={{ margin: 0, color: 'var(--color-danger)' }}>Delete Account</h3>
            </div>
            <p style={{ fontSize: '0.875rem', color: 'var(--color-text-secondary)', marginBottom: '1rem', lineHeight: 1.5 }}>
              Permanently close and deactivate your faculty account. Any pending booking requests will be invalidated, while approved historical records will be retained for institutional audits.
            </p>
            <button
              type="button"
              className="btn btn-danger"
              onClick={() => {
                setDeleteError('');
                setDeleteConfirmationText('');
                setShowDeleteModal(true);
              }}
              style={{ display: 'inline-flex', alignItems: 'center', gap: '0.5rem' }}
            >
              <Trash2 size={16} />
              <span>Delete My Account</span>
            </button>
          </div>
        </div>
      </div>

      {/* Delete Account Confirmation Dialog */}
      {showDeleteModal && (
        <div className="modal-overlay" onClick={() => !deletingAccount && setShowDeleteModal(false)}>
          <div className="modal-dialog" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '460px' }}>
            <div className="modal-header">
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: 'var(--color-danger)' }}>
                <AlertTriangle size={20} />
                <h3 className="modal-title" style={{ color: 'var(--color-danger)' }}>Confirm Account Deletion</h3>
              </div>
            </div>
            <div className="modal-body">
              <p style={{ fontSize: '0.9rem', color: 'var(--color-text-secondary)', marginBottom: '1rem', lineHeight: 1.5 }}>
                Are you sure you want to delete your account? This action is <strong>irreversible</strong>:
              </p>
              <ul style={{ paddingLeft: '1.25rem', fontSize: '0.85rem', color: 'var(--color-text-secondary)', marginBottom: '1rem', lineHeight: 1.6 }}>
                <li>Your profile credentials and authentication tokens will be immediately invalidated.</li>
                <li>Any currently pending booking requests will be cancelled automatically.</li>
                <li>Past event records remain archived for administrative compliance.</li>
              </ul>

              {deleteError && (
                <div className="alert alert-error" style={{ marginBottom: '1rem' }}>
                  <AlertCircle size={16} />
                  <span>{deleteError}</span>
                </div>
              )}

              <div className="form-group">
                <label className="form-label" style={{ fontSize: '0.85rem' }}>
                  Type <strong>DELETE</strong> in capital letters to confirm:
                </label>
                <input
                  type="text"
                  className="form-control"
                  placeholder="DELETE"
                  value={deleteConfirmationText}
                  onChange={(e) => setDeleteConfirmationText(e.target.value)}
                  autoFocus
                />
              </div>
            </div>
            <div className="modal-footer">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setShowDeleteModal(false)}
                disabled={deletingAccount}
              >
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-danger"
                onClick={handleDeleteAccount}
                disabled={deletingAccount || deleteConfirmationText !== 'DELETE'}
              >
                {deletingAccount ? 'Deleting...' : 'Permanently Delete'}
              </button>
            </div>
          </div>
        </div>
      )}

      <InlineDepartmentModal
        isOpen={showDeptModal}
        onClose={() => setShowDeptModal(false)}
        onCreated={(d) => {
          setDepartments(prev => [...prev, d]);
          setDepartment(d.name);
        }}
      />

      <InlineDesignationModal
        isOpen={showDesigModal}
        onClose={() => setShowDesigModal(false)}
        onCreated={(d) => {
          setDesignations(prev => [...prev, d]);
          setDesignation(d.title);
        }}
      />
    </div>
  );
}
