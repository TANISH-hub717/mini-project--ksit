import React, { useState, useEffect, useRef } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import PasswordField from '../components/PasswordField';
import FormFieldLabel from '../components/FormFieldLabel';
import EmailOtpVerificationSection from '../components/EmailOtpVerificationSection';
import { useFormEnterNavigation } from '../utils/formNavigation';
import PasswordInfoButton from '../components/PasswordInfoButton';
import PasswordRequirementsChecklist from '../components/PasswordRequirementsChecklist';
import { evaluatePasswordPolicy, getPasswordValidationError } from '../utils/passwordPolicy';
import {
  ShieldCheck,
  User as UserIcon,
  Phone,
  IdCard,
  AlertCircle
} from 'lucide-react';
import leftLogo from '../assets/ksit/leftlogo.png';
import sangamLogo from '../assets/ksit/sangam.jpeg';

export default function SetupAdminPage() {
  const { bootstrapAdmin } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [staffId, setStaffId] = useState('ADMIN-01');
  const [phone, setPhone] = useState('');

  const [emailVerified, setEmailVerified] = useState(false);
  const [verificationCode, setVerificationCode] = useState('');

  const [isAllowed, setIsAllowed] = useState(true);
  const [checking, setChecking] = useState(true);
  const staffIdInputRef = useRef(null);
  const { formRef, handleKeyDown } = useFormEnterNavigation();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    api.getSystemStatus().then(res => {
      if (res.success && res.data) {
        setIsAllowed(!(res.data.hasAdmin ?? res.data.isInitialized));
      }
    }).catch(err => {
      console.warn('Could not check system status:', err);
    }).finally(() => {
      setChecking(false);
    });
  }, []);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!emailVerified) {
      setError('Please send and verify the 6-digit OTP code for your institutional email first.');
      return;
    }

    const phoneDigits = phone.replace(/\D/g, '');
    if (!phone.trim() || phoneDigits.length < 10) {
      setError('Please enter a valid 10-digit mobile number.');
      return;
    }

    const policyErr = getPasswordValidationError(password);
    if (policyErr) {
      setError(policyErr);
      return;
    }

    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setLoading(true);
    try {
      await bootstrapAdmin({
        fullName: fullName.trim(),
        email: email.trim().toLowerCase(),
        password,
        staffId: staffId.trim() || null,
        phone: phone.trim() || null,
        verificationCode: verificationCode.trim()
      });

      navigate('/admin');
    } catch (err) {
      setError(err.message || 'Administrator bootstrap failed.');
    } finally {
      setLoading(false);
    }
  };

  if (checking) {
    return (
      <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '60vh' }}>
        <p style={{ color: 'var(--color-text-muted)' }}>Checking system initialization status...</p>
      </div>
    );
  }

  if (!isAllowed) {
    return (
      <div className="auth-container">
        <div className="auth-card" style={{ textAlign: 'center' }}>
          <ShieldCheck size={48} style={{ color: 'var(--color-primary)', margin: '0 auto 1rem' }} />
          <h2 className="auth-title">System Already Initialized</h2>
          <p className="auth-subtitle" style={{ marginBottom: '1.5rem' }}>
            An administrator account is already configured for this campus. Initial bootstrap setup is locked.
          </p>
          <Link to="/login" className="btn btn-primary" style={{ display: 'inline-flex' }}>
            Go to Sign In
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div className="auth-container">
      <div className="auth-card" style={{ maxWidth: '580px' }}>
        <div className="auth-header">
          <div className="auth-brand-logos">
            <img src={sangamLogo} alt="Kammavari Sangham" className="auth-emblem" />
            <img src={leftLogo} alt="KSIT Crest" className="auth-emblem" />
          </div>
          <h2 className="auth-title">KSIT Root Administration Setup</h2>
          <p className="auth-subtitle">Configure primary administrative authority for KSIT Facilities</p>
        </div>

        {error && (
          <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
            <AlertCircle size={18} />
            <span>{error}</span>
          </div>
        )}

        <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit} className="auth-form">
          <div className="form-group">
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

          <EmailOtpVerificationSection
            email={email}
            onEmailChange={setEmail}
            fullName={fullName}
            emailVerified={emailVerified}
            onVerifiedChange={setEmailVerified}
            verificationCode={verificationCode}
            onVerificationCodeChange={setVerificationCode}
            label="Institutional Email"
            placeholder="abc@gmail.com"
            otpInputId="admin-verification-code"
            invalidEmailMessage="Please enter a valid institutional email address first."
            expiryHint="(valid for 2 minutes)."
            lockedHint="Verify your institutional email with the 6-digit OTP to unlock Admin Staff ID, Phone, and Password fields."
            onClearParentError={() => setError('')}
            onUnlockedFocus={() => staffIdInputRef.current?.focus()}
          />

          {emailVerified && (
            <>
              <div className="form-grid-2 form-grid-2-compact">
                <div className="form-group">
                  <FormFieldLabel optional>Admin Staff ID</FormFieldLabel>
                  <div className="input-with-icon">
                    <IdCard size={16} className="input-icon" />
                    <input
                      ref={staffIdInputRef}
                      type="text"
                      className="form-control"
                      value={staffId}
                      onChange={(e) => setStaffId(e.target.value)}
                    />
                  </div>
                </div>

                <div className="form-group">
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

                <div className="form-group">
                  <div className="password-label-row">
                    <FormFieldLabel required style={{ marginBottom: 0 }}>Admin Password</FormFieldLabel>
                    <PasswordInfoButton />
                  </div>
                  <PasswordField
                    placeholder="Min 8 chars, upper, lower, number"
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    autoComplete="new-password"
                    required
                  />
                  <PasswordRequirementsChecklist password={password} />
                </div>

                <div className="form-group">
                  <FormFieldLabel required>Confirm Password</FormFieldLabel>
                  <PasswordField
                    placeholder="Re-enter password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                    autoComplete="new-password"
                    required
                  />
                  {confirmPassword && password !== confirmPassword && (
                    <p className="password-mismatch-msg" role="alert">
                      Passwords do not match.
                    </p>
                  )}
                </div>
              </div>

              <button
                type="submit"
                className="btn btn-primary btn-block"
                disabled={
                  loading ||
                  !emailVerified ||
                  phone.replace(/\D/g, '').length < 10 ||
                  !evaluatePasswordPolicy(password).isValid ||
                  password !== confirmPassword
                }
                style={{ marginTop: '1.25rem', width: '100%', backgroundColor: 'var(--color-accent-terracotta)' }}
              >
                <span>{loading ? 'Bootstrapping Admin...' : 'Bootstrap Administrator Account'}</span>
              </button>
            </>
          )}
        </form>
      </div>
    </div>
  );
}
