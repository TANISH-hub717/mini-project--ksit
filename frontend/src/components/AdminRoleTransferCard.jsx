import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import PasswordField from './PasswordField';
import PasswordInfoButton from './PasswordInfoButton';
import PasswordRequirementsChecklist from './PasswordRequirementsChecklist';
import ConfirmationDialog from './ConfirmationDialog';
import FormFieldLabel from './FormFieldLabel';
import { useFormEnterNavigation, focusFirstInvalidField } from '../utils/formNavigation';
import { evaluatePasswordPolicy, getPasswordValidationError } from '../utils/passwordPolicy';
import {
  UserCog,
  Mail,
  User as UserIcon,
  Phone,
  ShieldCheck,
  RefreshCw,
  CheckCircle2,
  AlertCircle,
  ArrowRightLeft
} from 'lucide-react';

export default function AdminRoleTransferCard() {
  const { user, transferAdminRole } = useAuth();
  const navigate = useNavigate();

  const [targetEmail, setTargetEmail] = useState('');
  const [targetInfo, setTargetInfo] = useState(null);
  const [checkingTarget, setCheckingTarget] = useState(false);

  const [targetFullName, setTargetFullName] = useState('');
  const [targetPhone, setTargetPhone] = useState('');
  const [newAdminPassword, setNewAdminPassword] = useState('');
  const [confirmNewPassword, setConfirmNewPassword] = useState('');

  const [currentPassword, setCurrentPassword] = useState('');

  const [otpSent, setOtpSent] = useState(false);
  const [otpVerified, setOtpVerified] = useState(false);
  const [sendingOtp, setSendingOtp] = useState(false);
  const [verifyingOtp, setVerifyingOtp] = useState(false);
  const [otpCode, setOtpCode] = useState('');
  const [otpError, setOtpError] = useState('');
  const [otpCooldown, setOtpCooldown] = useState(0);
  const [otpMailDelivered, setOtpMailDelivered] = useState(true);
  const [otpSmtpConfigured, setOtpSmtpConfigured] = useState(true);

  const [formError, setFormError] = useState('');
  const [showConfirmModal, setShowConfirmModal] = useState(false);
  const [transferring, setTransferring] = useState(false);

  const { formRef, handleKeyDown } = useFormEnterNavigation();

  useEffect(() => {
    if (otpCooldown <= 0) return;
    const id = setTimeout(() => setOtpCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearTimeout(id);
  }, [otpCooldown]);

  const needsInitialPasswordSetup = user?.passwordConfigured === false;
  const requiresNewAccountFields = !targetInfo || !targetInfo.exists;

  const inspectTargetEmail = async (rawEmail) => {
    const clean = (rawEmail || '').trim().toLowerCase();
    if (!clean || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(clean)) {
      setTargetInfo(null);
      return null;
    }
    setCheckingTarget(true);
    try {
      const res = await api.checkAdminTransferTarget(clean);
      if (res.success && res.data) {
        setTargetInfo(res.data);
        if (res.data.exists && res.data.fullName) {
          setTargetFullName(res.data.fullName);
        }
        return res.data;
      }
    } catch {
      setTargetInfo(null);
    } finally {
      setCheckingTarget(false);
    }
    return null;
  };

  const handleSendOtp = async () => {
    setOtpError('');
    setFormError('');
    setSendingOtp(true);
    try {
      const res = await api.sendAdminTransferCode();
      if (res.success) {
        setOtpSent(true);
        setOtpVerified(false);
        setOtpCooldown(res.data?.resendCooldownSeconds || 60);
        setOtpMailDelivered(res.data?.mailDelivered !== false);
        setOtpSmtpConfigured(res.data?.smtpConfigured !== false);
      }
    } catch (err) {
      setOtpError(err.message || 'Failed to send verification code.');
    } finally {
      setSendingOtp(false);
    }
  };

  const handleVerifyOtp = async () => {
    if (!/^\d{6}$/.test(otpCode.trim())) {
      setOtpError('Please enter the 6-digit verification code.');
      return;
    }
    setOtpError('');
    setVerifyingOtp(true);
    try {
      const res = await api.verifyAdminTransferCode({ code: otpCode.trim() });
      if (res.success) {
        setOtpVerified(true);
      }
    } catch (err) {
      setOtpError(err.message || 'Invalid verification code.');
      setOtpVerified(false);
    } finally {
      setVerifyingOtp(false);
    }
  };

  const handleReviewSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    const cleanEmail = targetEmail.trim().toLowerCase();
    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      setFormError('Please enter a valid target email address.');
      focusFirstInvalidField(formRef.current);
      return;
    }

    const latestTarget = targetInfo ?? (await inspectTargetEmail(cleanEmail));
    if (latestTarget && !latestTarget.eligible) {
      setFormError(latestTarget.message || 'The selected account is not eligible for administrator transfer.');
      return;
    }

    const creatingNew = !latestTarget || !latestTarget.exists;
    if (creatingNew) {
      if (!targetFullName.trim()) {
        setFormError('Full name is required when creating a new administrator account.');
        focusFirstInvalidField(formRef.current);
        return;
      }
      const digits = targetPhone.replace(/\D/g, '');
      if (!targetPhone.trim() || digits.length < 10) {
        setFormError('Please enter a valid 10-digit contact phone number for the new administrator.');
        focusFirstInvalidField(formRef.current);
        return;
      }
      const pwdErr = getPasswordValidationError(newAdminPassword, 'Initial Password');
      if (pwdErr) {
        setFormError(pwdErr);
        focusFirstInvalidField(formRef.current);
        return;
      }
      if (newAdminPassword !== confirmNewPassword) {
        setFormError('Initial administrator passwords do not match.');
        focusFirstInvalidField(formRef.current);
        return;
      }
    }

    if (!needsInitialPasswordSetup && !currentPassword) {
      setFormError('Please enter your current administrator password.');
      focusFirstInvalidField(formRef.current);
      return;
    }

    if (!otpVerified) {
      setFormError('Please send and verify the 6-digit email OTP before transferring the administrator role.');
      return;
    }

    setShowConfirmModal(true);
  };

  const handleConfirmTransfer = async () => {
    setFormError('');
    setTransferring(true);
    try {
      const cleanEmail = targetEmail.trim().toLowerCase();
      const res = await transferAdminRole({
        targetEmail: cleanEmail,
        targetFullName: targetFullName.trim() || undefined,
        targetPhone: targetPhone.trim() || undefined,
        newAdminPassword: requiresNewAccountFields ? newAdminPassword : undefined,
        currentPassword,
        verificationCode: otpCode.trim()
      });
      setShowConfirmModal(false);
      navigate('/dashboard', {
        replace: true,
        state: {
          adminTransferSuccess:
            res?.message ||
            `Administrator role transferred to ${targetFullName.trim() || cleanEmail}. You are now signed in with Faculty Portal access.`
        }
      });
    } catch (err) {
      setShowConfirmModal(false);
      setFormError(err.message || 'Could not complete administrator role transfer.');
    } finally {
      setTransferring(false);
    }
  };

  const displayRecipient = targetFullName.trim()
    ? `${targetFullName.trim()} (${targetEmail.trim().toLowerCase()})`
    : targetEmail.trim().toLowerCase();

  return (
    <>
      <div id="transfer-admin" className="form-card" style={{ borderColor: '#cbd5e1' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem', marginBottom: '0.75rem', color: 'var(--color-ksit-navy)' }}>
          <UserCog size={20} />
          <h3 className="form-card-title" style={{ margin: 0 }}>Transfer Administrator Role</h3>
        </div>

        <p style={{ fontSize: '0.88rem', color: 'var(--color-text-secondary)', marginBottom: '1.1rem', lineHeight: 1.55 }}>
          Hand over System Administrator privileges to another person (by elevating an existing approved account or provisioning a new administrator account). After transfer, your account automatically transitions to an approved <strong>Faculty Member</strong> account.
        </p>

        {formError && (
          <div className="alert alert-error" role="alert" style={{ marginBottom: '1rem' }}>
            <AlertCircle size={16} />
            <span>{formError}</span>
          </div>
        )}

        <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleReviewSubmit}>
          {/* Target Email */}
          <div className="form-group" style={{ marginBottom: '1rem' }}>
            <FormFieldLabel required>New Administrator Email</FormFieldLabel>
            <div style={{ display: 'flex', gap: '0.5rem', alignItems: 'stretch', flexWrap: 'wrap' }}>
              <div className="input-with-icon" style={{ flex: '1 1 220px' }}>
                <Mail size={16} className="input-icon" />
                <input
                  type="email"
                  className="form-control"
                  placeholder="incoming.admin@ksit.edu.in"
                  value={targetEmail}
                  onChange={(e) => {
                    setTargetEmail(e.target.value);
                    setTargetInfo(null);
                    if (formError) setFormError('');
                  }}
                  onBlur={() => inspectTargetEmail(targetEmail)}
                  required
                />
              </div>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => inspectTargetEmail(targetEmail)}
                disabled={checkingTarget || !targetEmail.includes('@')}
              >
                {checkingTarget ? 'Checking...' : 'Check Email'}
              </button>
            </div>

            {targetInfo && (
              <div
                className={`alert ${targetInfo.eligible ? 'alert-info' : 'alert-error'}`}
                style={{ marginTop: '0.6rem', marginBottom: 0, fontSize: '0.84rem' }}
              >
                {targetInfo.eligible ? <CheckCircle2 size={16} /> : <AlertCircle size={16} />}
                <span>{targetInfo.message}</span>
              </div>
            )}
          </div>

          {requiresNewAccountFields && (
            <>
              <div className="form-group" style={{ marginBottom: '1rem' }}>
                <FormFieldLabel required>Full Name</FormFieldLabel>
                <div className="input-with-icon">
                  <UserIcon size={16} className="input-icon" />
                  <input
                    type="text"
                    className="form-control"
                    placeholder="e.g., Dr. Ramesh Kumar"
                    value={targetFullName}
                    onChange={(e) => setTargetFullName(e.target.value)}
                    required
                  />
                </div>
              </div>

              <div className="form-group" style={{ marginBottom: '1rem' }}>
                <FormFieldLabel required>Contact Phone</FormFieldLabel>
                <div className="input-with-icon">
                  <Phone size={16} className="input-icon" />
                  <input
                    type="tel"
                    className="form-control"
                    placeholder="10-digit mobile number"
                    value={targetPhone}
                    onChange={(e) => setTargetPhone(e.target.value)}
                    required
                  />
                </div>
                {targetPhone.trim() && targetPhone.replace(/\D/g, '').length < 10 && (
                  <p className="password-mismatch-msg" role="alert">
                    Please enter a 10-digit mobile number.
                  </p>
                )}
              </div>

              <div className="form-group" style={{ marginBottom: '1rem' }}>
                <div className="password-label-row">
                  <FormFieldLabel required>Initial Temporary Password</FormFieldLabel>
                  <PasswordInfoButton />
                </div>
                <PasswordField
                  value={newAdminPassword}
                  onChange={(e) => setNewAdminPassword(e.target.value)}
                  placeholder="Create temporary password for new admin"
                  autoComplete="new-password"
                  required
                />
                <PasswordRequirementsChecklist password={newAdminPassword} />
              </div>

              <div className="form-group" style={{ marginBottom: '1.15rem' }}>
                <FormFieldLabel required>Confirm Initial Password</FormFieldLabel>
                <PasswordField
                  value={confirmNewPassword}
                  onChange={(e) => setConfirmNewPassword(e.target.value)}
                  placeholder="Re-enter temporary password"
                  autoComplete="new-password"
                  required
                />
                {confirmNewPassword && newAdminPassword !== confirmNewPassword && (
                  <p className="password-mismatch-msg" role="alert">
                    Initial passwords do not match.
                  </p>
                )}
              </div>
            </>
          )}

          {/* Outgoing Admin Current Password */}
          {!needsInitialPasswordSetup && (
            <div className="form-group" style={{ marginBottom: '1rem' }}>
              <FormFieldLabel required>Your Current Administrator Password</FormFieldLabel>
              <PasswordField
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                placeholder="Enter your password to authorize transfer"
                autoComplete="current-password"
                required
              />
            </div>
          )}

          {/* Admin Email OTP Verification */}
          <div className="form-group" style={{ marginBottom: '1.25rem' }}>
            <FormFieldLabel required>Administrator Email Verification</FormFieldLabel>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.5rem', flexWrap: 'wrap' }}>
              <span style={{ fontSize: '0.84rem', color: 'var(--color-text-secondary)' }}>
                6-digit OTP will be sent to <strong>{user?.email}</strong>
              </span>
              {!otpVerified && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={handleSendOtp}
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
                  <span>Confirm Administrator OTP</span>
                </div>
                <p style={{ fontSize: '0.81rem', color: 'var(--color-text-secondary)', marginBottom: '0.6rem', lineHeight: 1.4 }}>
                  {otpMailDelivered
                    ? <>We sent a 6-digit code to <strong>{user?.email}</strong> (valid for 2 minutes).</>
                    : otpSmtpConfigured
                      ? <>SMTP is configured, but could not reach the mail server. Check the backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>
                      : <>SMTP is not configured locally. Check the backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>}
                </p>
                <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
                  <input
                    id="admin-transfer-otp"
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
                    onClick={handleVerifyOtp}
                    disabled={verifyingOtp || !/^\d{6}$/.test(otpCode.trim())}
                  >
                    {verifyingOtp ? 'Verifying...' : 'Verify OTP'}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    disabled={otpCooldown > 0 || sendingOtp}
                    onClick={handleSendOtp}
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
                <span>Administrator transfer code verified ({user?.email})</span>
              </div>
            )}
          </div>

          <button
            type="submit"
            className="btn btn-primary"
            disabled={
              transferring ||
              !targetEmail.trim() ||
              (!needsInitialPasswordSetup && !currentPassword) ||
              !otpVerified ||
              (targetInfo && !targetInfo.eligible) ||
              (requiresNewAccountFields &&
                (!targetFullName.trim() ||
                  targetPhone.replace(/\D/g, '').length < 10 ||
                  !evaluatePasswordPolicy(newAdminPassword).isValid ||
                  newAdminPassword !== confirmNewPassword))
            }
          >
            <ArrowRightLeft size={16} />
            <span>{transferring ? 'Transferring Role...' : 'Transfer Administrator Role'}</span>
          </button>
        </form>
      </div>

      <ConfirmationDialog
        isOpen={showConfirmModal}
        title="Confirm Administrator Role Transfer"
        message={`Transfer the System Administrator role to ${displayRecipient}? Upon confirmation, your account (${user?.email}) will immediately step down to an approved Faculty account and both email addresses will be notified.`}
        confirmText="Confirm Transfer"
        cancelText="Cancel"
        isDanger={true}
        loading={transferring}
        onConfirm={handleConfirmTransfer}
        onCancel={() => !transferring && setShowConfirmModal(false)}
      />
    </>
  );
}
