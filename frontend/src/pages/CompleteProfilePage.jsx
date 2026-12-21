import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import PasswordField from '../components/PasswordField';
import PasswordInfoButton from '../components/PasswordInfoButton';
import PasswordRequirementsChecklist from '../components/PasswordRequirementsChecklist';
import FormFieldLabel from '../components/FormFieldLabel';
import { evaluatePasswordPolicy, getPasswordValidationError } from '../utils/passwordPolicy';
import { useFormEnterNavigation } from '../utils/formNavigation';
import leftLogo from '../assets/ksit/leftlogo.png';
import {
  User as UserIcon,
  Mail,
  Phone,
  IdCard,
  AlertCircle,
  ArrowRight,
  ShieldCheck,
  RefreshCw,
  CheckCircle2,
  LogOut
} from 'lucide-react';

export default function CompleteProfilePage() {
  const { user, saveOnboardingDraft, completeGoogleProfile, logout } = useAuth();
  const navigate = useNavigate();

  const initialFullName =
    user?.fullName && user.fullName !== 'Faculty Member' ? user.fullName : '';

  const [fullName, setFullName] = useState(initialFullName);
  const [department, setDepartment] = useState(user?.department || '');
  const [designation, setDesignation] = useState(user?.designation || '');
  const [staffId, setStaffId] = useState(user?.staffId || '');
  const [phone, setPhone] = useState(user?.phone || '');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [departments, setDepartments] = useState([]);
  const [designations, setDesignations] = useState([]);
  const [catalogError, setCatalogError] = useState('');

  const [codeSent, setCodeSent] = useState(false);
  const [otpVerified, setOtpVerified] = useState(false);
  const [sendingCode, setSendingCode] = useState(false);
  const [verifyingCode, setVerifyingCode] = useState(false);
  const [verificationCode, setVerificationCode] = useState('');
  const [otpError, setOtpError] = useState('');
  const [resendCooldown, setResendCooldown] = useState(0);
  const [mailDelivered, setMailDelivered] = useState(true);
  const [smtpConfigured, setSmtpConfigured] = useState(true);

  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const otpInputRef = useRef(null);
  const { formRef, handleKeyDown, focusFirstInvalid } = useFormEnterNavigation();

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const id = setTimeout(() => setResendCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearTimeout(id);
  }, [resendCooldown]);

  useEffect(() => {
    let active = true;
    Promise.all([api.getDepartments(), api.getDesignations()])
      .then(([deptRes, desigRes]) => {
        if (!active) return;
        if (deptRes?.success && Array.isArray(deptRes.data)) {
          setDepartments(deptRes.data);
        }
        if (desigRes?.success && Array.isArray(desigRes.data)) {
          setDesignations(desigRes.data);
        }
      })
      .catch((err) => {
        if (!active) return;
        setCatalogError(err.message || 'Could not load departments and designations.');
      });
    return () => {
      active = false;
    };
  }, []);

  const persistDraft = async (overrides = {}) => {
    try {
      await saveOnboardingDraft({
        fullName: (overrides.fullName ?? fullName).trim(),
        department: overrides.department ?? department,
        designation: overrides.designation ?? designation,
        phone: overrides.phone ?? phone,
        staffId: overrides.staffId ?? staffId
      });
    } catch {
      // Keep draft save non-blocking while editing; strict validation runs on submit
    }
  };

  const handleSendOtp = async () => {
    if (resendCooldown > 0 || sendingCode) return;
    setError('');
    setOtpError('');
    setSendingCode(true);
    try {
      const res = await api.sendOnboardingCode();
      setMailDelivered(Boolean(res.data?.mailDelivered));
      setSmtpConfigured(Boolean(res.data?.smtpConfigured ?? res.data?.mailDelivered));
      setResendCooldown(res.data?.resendCooldownSeconds || 60);
      setVerificationCode('');
      setOtpVerified(false);
      setCodeSent(true);
      setTimeout(() => {
        otpInputRef.current?.focus();
      }, 0);
    } catch (err) {
      setOtpError(err.message || 'Could not send verification code.');
    } finally {
      setSendingCode(false);
    }
  };

  const handleVerifyOtp = async () => {
    const cleanCode = verificationCode.trim();
    if (!/^\d{6}$/.test(cleanCode)) {
      setOtpError('Please enter the 6-digit verification code.');
      otpInputRef.current?.focus();
      return;
    }

    setError('');
    setOtpError('');
    setVerifyingCode(true);
    try {
      await api.verifyOnboardingCode({ code: cleanCode });
      setOtpVerified(true);
    } catch (err) {
      setOtpError(err.message || 'Invalid verification code.');
    } finally {
      setVerifyingCode(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!fullName.trim()) {
      setError('Full Name is required.');
      focusFirstInvalid();
      return;
    }

    const phoneDigits = phone.replace(/\D/g, '');
    if (!phone.trim() || phoneDigits.length < 10) {
      setError('Please enter a valid 10-digit contact number.');
      focusFirstInvalid();
      return;
    }

    if (!department.trim()) {
      setError('Please select a Department.');
      focusFirstInvalid();
      return;
    }

    if (!designation.trim()) {
      setError('Please select a Designation.');
      focusFirstInvalid();
      return;
    }

    const policyErr = getPasswordValidationError(password);
    if (policyErr) {
      setError(policyErr);
      focusFirstInvalid();
      return;
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      focusFirstInvalid();
      return;
    }

    if (!otpVerified) {
      setError('Please send and verify the 6-digit email OTP code to set your portal password.');
      return;
    }

    setSubmitting(true);
    try {
      const result = await completeGoogleProfile({
        fullName: fullName.trim(),
        department: department.trim(),
        designation: designation.trim(),
        phone: phone.trim(),
        staffId: staffId.trim() ? staffId.trim() : null,
        password,
        confirmPassword,
        verificationCode: verificationCode.trim()
      });

      navigate('/login', {
        replace: true,
        state: {
          pendingApprovalMessage:
            `Profile completed for ${result.user?.email || user?.email}! Your faculty registration has been submitted for administrator approval. You will receive an email with a sign-in link once approved.`
        }
      });
    } catch (err) {
      setError(err.message || 'Could not complete your faculty profile. Please verify all details.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleSwitchAccount = () => {
    logout();
    navigate('/login', { replace: true });
  };

  return (
    <div className="auth-container">
      <div className="auth-card" style={{ maxWidth: '660px' }}>
        <div className="auth-header">
          <div className="auth-brand-logos">
            <img src={leftLogo} alt="KSIT Crest" className="auth-emblem" />
          </div>
          <h2 className="auth-title">Complete Your Faculty Profile</h2>
          <p className="auth-subtitle">
            K. S. Institute of Technology • Mandatory Onboarding Before Administrator Review
          </p>
        </div>

        <div className="alert alert-info" style={{ marginBottom: '1.25rem', fontSize: '0.86rem' }}>
          <ShieldCheck size={18} style={{ flexShrink: 0 }} />
          <span>
            You signed in with Google as <strong>{user?.email}</strong>. Complete your faculty details and set a separate portal password below to submit your account for administrator approval.
          </span>
        </div>

        {(error || catalogError) && (
          <div className="alert alert-error" role="alert" style={{ marginBottom: '1.25rem' }}>
            <AlertCircle size={18} />
            <span>{error || catalogError}</span>
          </div>
        )}

        <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit} className="auth-form">
          <div className="form-grid-2 form-grid-2-compact">
            <div className="form-group" style={{ gridColumn: 'span 2' }}>
              <FormFieldLabel required>Full Name</FormFieldLabel>
              <div className="input-with-icon">
                <UserIcon size={16} className="input-icon" />
                <input
                  type="text"
                  className="form-control"
                  placeholder="Prof. / Dr. Jane Doe"
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  onBlur={() => persistDraft()}
                  required
                />
              </div>
            </div>

            <div className="form-group" style={{ gridColumn: 'span 2' }}>
              <FormFieldLabel required>College Email Address (Google Verified)</FormFieldLabel>
              <div className="input-with-icon">
                <Mail size={16} className="input-icon" />
                <input
                  type="email"
                  className="form-control"
                  value={user?.email || ''}
                  readOnly
                  disabled
                  data-skip-enter-nav="true"
                  style={{ backgroundColor: '#f1f5f9', cursor: 'not-allowed', color: '#334155' }}
                />
              </div>
            </div>

            <div className="form-group">
              <FormFieldLabel required>Contact Number</FormFieldLabel>
              <div className="input-with-icon">
                <Phone size={16} className="input-icon" />
                <input
                  type="tel"
                  className="form-control"
                  placeholder="10-digit mobile number"
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  onBlur={() => persistDraft()}
                  required
                />
              </div>
              {phone.trim() && phone.replace(/\D/g, '').length < 10 && (
                <p className="password-mismatch-msg" role="alert">
                  Please enter a 10-digit mobile number.
                </p>
              )}
            </div>

            <div className="form-group">
              <FormFieldLabel optional>Faculty ID</FormFieldLabel>
              <div className="input-with-icon">
                <IdCard size={16} className="input-icon" />
                <input
                  type="text"
                  className="form-control"
                  placeholder="e.g. FAC-2024"
                  value={staffId}
                  onChange={(e) => setStaffId(e.target.value)}
                  onBlur={() => persistDraft()}
                />
              </div>
            </div>

            <div className="form-group">
              <FormFieldLabel required>Department</FormFieldLabel>
              <select
                className="form-control"
                value={department}
                onChange={(e) => {
                  const next = e.target.value;
                  setDepartment(next);
                  persistDraft({ department: next });
                }}
                required
              >
                <option value="">
                  {departments.length === 0 ? 'No active departments configured' : 'Select Department...'}
                </option>
                {departments.map((d) => (
                  <option key={d.id} value={d.name}>
                    {d.name} {d.code ? `(${d.code})` : ''}
                  </option>
                ))}
              </select>
              {departments.length === 0 && (
                <small className="form-hint">Ask the administrator to configure active departments first.</small>
              )}
            </div>

            <div className="form-group">
              <FormFieldLabel required>Designation</FormFieldLabel>
              <select
                className="form-control"
                value={designation}
                onChange={(e) => {
                  const next = e.target.value;
                  setDesignation(next);
                  persistDraft({ designation: next });
                }}
                required
              >
                <option value="">
                  {designations.length === 0 ? 'No active designations configured' : 'Select Designation...'}
                </option>
                {designations.map((d) => (
                  <option key={d.id} value={d.title}>
                    {d.title}
                  </option>
                ))}
              </select>
              {designations.length === 0 && (
                <small className="form-hint">Ask the administrator to configure active designations first.</small>
              )}
            </div>

            <div className="form-group">
              <div className="password-label-row">
                <FormFieldLabel required style={{ marginBottom: 0 }}>Portal Password</FormFieldLabel>
                <PasswordInfoButton />
              </div>
              <PasswordField
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Min 8 chars, upper, lower, number"
                autoComplete="new-password"
                required
              />
              <PasswordRequirementsChecklist password={password} />
            </div>

            <div className="form-group">
              <FormFieldLabel required>Confirm Password</FormFieldLabel>
              <PasswordField
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Re-enter password"
                autoComplete="new-password"
                required
              />
              {confirmPassword && password !== confirmPassword && (
                <p className="password-mismatch-msg" role="alert">
                  Passwords do not match.
                </p>
              )}
            </div>

            <div className="form-group" style={{ gridColumn: 'span 2', marginTop: '0.25rem' }}>
              <FormFieldLabel required>Email OTP Verification (For Portal Password Setup)</FormFieldLabel>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.6rem', flexWrap: 'wrap' }}>
                <span style={{ fontSize: '0.84rem', color: 'var(--color-text-secondary)' }}>
                  Send a 6-digit verification code to <strong>{user?.email}</strong> to confirm password setup.
                </span>
                {!otpVerified && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={handleSendOtp}
                    disabled={sendingCode || resendCooldown > 0}
                  >
                    {sendingCode
                      ? 'Sending...'
                      : codeSent
                        ? (resendCooldown > 0 ? `Resend (${resendCooldown}s)` : 'Resend Code')
                        : 'Send Verification Code'}
                  </button>
                )}
              </div>

              {otpError && (
                <div className="alert alert-error" role="alert" style={{ marginTop: '0.6rem', marginBottom: 0, padding: '0.55rem 0.75rem', fontSize: '0.84rem' }}>
                  <AlertCircle size={15} />
                  <span>{otpError}</span>
                </div>
              )}

              {codeSent && !otpVerified && (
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
                    {mailDelivered
                      ? <>We sent a 6-digit code to <strong>{user?.email}</strong> (valid for 2 minutes).</>
                      : smtpConfigured
                        ? <>SMTP is configured, but could not reach the mail server. Check your network connection or the Spring Boot backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>
                        : <>SMTP is not configured locally. Check the Spring Boot backend console for the 6-digit code generated for <strong>{user?.email}</strong>.</>}
                  </p>
                  <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
                    <input
                      ref={otpInputRef}
                      id="onboarding-verification-code"
                      type="text"
                      inputMode="numeric"
                      maxLength={6}
                      className="form-control"
                      placeholder="6-digit OTP"
                      value={verificationCode}
                      onChange={(e) => {
                        setVerificationCode(e.target.value.replace(/\D/g, '').slice(0, 6));
                        if (otpError) setOtpError('');
                      }}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') {
                          e.preventDefault();
                          e.stopPropagation();
                          handleVerifyOtp();
                        }
                      }}
                      style={{ flex: '1 1 150px', maxWidth: '200px' }}
                    />
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      onClick={handleVerifyOtp}
                      disabled={verifyingCode || !/^\d{6}$/.test(verificationCode.trim())}
                    >
                      {verifyingCode ? 'Verifying...' : 'Verify OTP'}
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={resendCooldown > 0 || sendingCode}
                      onClick={handleSendOtp}
                    >
                      <RefreshCw size={13} />
                      <span>{resendCooldown > 0 ? `${resendCooldown}s` : 'Resend'}</span>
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
          </div>

          <button
            type="submit"
            className="btn btn-primary btn-block"
            disabled={
              submitting ||
              !fullName.trim() ||
              !department.trim() ||
              !designation.trim() ||
              phone.replace(/\D/g, '').length < 10 ||
              !evaluatePasswordPolicy(password).isValid ||
              password !== confirmPassword ||
              !otpVerified
            }
            style={{ marginTop: '1.25rem', width: '100%' }}
          >
            <span>{submitting ? 'Submitting Profile...' : 'Complete Profile & Submit for Approval'}</span>
            <ArrowRight size={16} />
          </button>
        </form>

        <div className="auth-footer" style={{ marginTop: '1.25rem' }}>
          <button
            type="button"
            onClick={handleSwitchAccount}
            style={{
              background: 'none',
              border: 'none',
              color: 'var(--color-primary)',
              fontWeight: 600,
              fontSize: '0.86rem',
              cursor: 'pointer',
              display: 'inline-flex',
              alignItems: 'center',
              gap: '0.35rem'
            }}
          >
            <LogOut size={14} />
            <span>Sign out & use a different account</span>
          </button>
        </div>
      </div>
    </div>
  );
}
