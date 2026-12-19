import React, { useState, useEffect, useCallback, useRef } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../services/api';
import { firebaseAuthService } from '../config/firebase';
import PasswordField from '../components/PasswordField';
import PasswordInfoButton from '../components/PasswordInfoButton';
import PasswordRequirementsChecklist from '../components/PasswordRequirementsChecklist';
import { evaluatePasswordPolicy, getPasswordValidationError } from '../utils/passwordPolicy';
import InlineDepartmentModal from '../components/InlineDepartmentModal';
import InlineDesignationModal from '../components/InlineDesignationModal';
import FormFieldLabel from '../components/FormFieldLabel';
import EmailOtpVerificationSection from '../components/EmailOtpVerificationSection';
import { useFormEnterNavigation } from '../utils/formNavigation';
import leftLogo from '../assets/ksit/leftlogo.png';
import sangamLogo from '../assets/ksit/sangam.jpeg';
import {
  User as UserIcon,
  Phone,
  IdCard,
  Plus,
  AlertCircle,
  ArrowRight,
  CheckCircle2
} from 'lucide-react';

export default function RegisterPage() {
  const { register, loginWithFirebaseToken, isAuthenticated, isOnboarding, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [staffId, setStaffId] = useState('');
  const [designation, setDesignation] = useState('');
  const [phone, setPhone] = useState('');
  const [department, setDepartment] = useState('');

  const [departments, setDepartments] = useState([]);
  const [designations, setDesignations] = useState([]);
  const [showDeptModal, setShowDeptModal] = useState(false);
  const [showDesigModal, setShowDesigModal] = useState(false);

  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const [error, setError] = useState('');
  const [emailVerified, setEmailVerified] = useState(false);
  const [verificationCode, setVerificationCode] = useState('');
  const [pendingApprovalMessage, setPendingApprovalMessage] = useState('');
  const departmentSelectRef = useRef(null);
  const { formRef, handleKeyDown } = useFormEnterNavigation();

  // Load department catalog
  const loadDepartments = useCallback(async () => {
    try {
      const res = await api.getDepartments();
      if (res.success && res.data) {
        setDepartments(res.data);
        if (res.data.length > 0 && !department) {
          setDepartment(res.data[0].name);
        }
      }
    } catch (err) {
      console.warn('Could not load departments:', err.message);
    }
  }, [department]);

  // Load designation catalog
  const loadDesignations = useCallback(async () => {
    try {
      const res = await api.getDesignations();
      if (res.success && res.data) {
        setDesignations(res.data);
        if (res.data.length > 0 && !designation) {
          setDesignation(res.data[0].title);
        }
      }
    } catch (err) {
      console.warn('Could not load designations:', err.message);
    }
  }, [designation]);

  useEffect(() => {
    if (isAuthenticated) {
      if (isOnboarding) {
        navigate('/complete-profile', { replace: true });
      } else {
        navigate(isAdmin ? '/admin' : '/dashboard', { replace: true });
      }
    }
  }, [isAuthenticated, isOnboarding, isAdmin, navigate]);

  useEffect(() => {
    loadDepartments();
    loadDesignations();
  }, [loadDepartments, loadDesignations]);

  const handleDepartmentCreated = (newDept) => {
    setDepartments(prev => [...prev, newDept]);
    setDepartment(newDept.name);
  };

  const handleDesignationCreated = (newDesig) => {
    setDesignations(prev => [...prev, newDesig]);
    setDesignation(newDesig.title);
  };

  const handleGoogleSignIn = async () => {
    setError('');
    setPendingApprovalMessage('');
    setGoogleLoading(true);
    try {
      const fbUser = await firebaseAuthService.signInWithGoogle();
      const idToken = await fbUser.getIdToken();
      const result = await loginWithFirebaseToken(idToken);
      if (result?.pendingApproval) {
        setPendingApprovalMessage(
          `Account created for ${result.user?.email || 'your Google email'}! Your faculty registration is pending administrator approval. You will receive an email with a sign-in link once approved.`
        );
        return;
      }
      if (result?.role === 'ROLE_FACULTY' && result?.profileCompleted === false) {
        navigate('/complete-profile', { replace: true });
        return;
      }
      navigate('/dashboard');
    } catch (err) {
      console.error('Google Sign-in failed on registration:', err);
      if (err.code === 'auth/popup-closed-by-user') {
        setError('Google sign-in was cancelled.');
      } else if (err.code === 'auth/popup-blocked') {
        setError('Google sign-in popup was blocked by your browser. Please look at the right side of your browser address bar, click the blocked popup icon, and select "Always allow popups" to proceed.');
      } else {
        setError(err.message || 'Failed to authenticate with Google. Please try standard registration.');
      }
    } finally {
      setGoogleLoading(false);
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (!fullName.trim()) {
      setError('Full Name is required.');
      return;
    }

    if (!email.trim()) {
      setError('College Email Address is required.');
      return;
    }

    if (!department) {
      setError('Please select a Department.');
      return;
    }

    if (!designation) {
      setError('Please select a Designation.');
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

    if (!emailVerified) {
      setError('Please send and verify the 6-digit OTP code for your email address first.');
      return;
    }

    const phoneDigits = phone.replace(/\D/g, '');
    if (!phone.trim() || phoneDigits.length < 10) {
      setError('Please enter a valid 10-digit mobile number.');
      return;
    }

    setLoading(true);
    setPendingApprovalMessage('');
    try {
      // 1. Verify OTP and register with backend
      const result = await register({
        fullName: fullName.trim(),
        email: email.trim().toLowerCase(),
        password,
        department: department.trim(),
        designation: designation.trim(),
        staffId: staffId.trim() ? staffId.trim() : null, // Optional
        phone: phone.trim() ? phone.trim() : null,
        verificationCode: verificationCode.trim()
      });

      // 2. Also register with Firebase client SDK if configured
      try {
        await firebaseAuthService.registerWithEmail(email.trim().toLowerCase(), password);
      } catch (fbErr) {
        console.info('Firebase client register optional status:', fbErr.message);
      }

      if (result?.pendingApproval) {
        setPendingApprovalMessage(
          `Registration submitted for ${email.trim().toLowerCase()}! Your faculty account is awaiting administrator approval. You will receive an email with a sign-in link once approved.`
        );
        return;
      }

      navigate('/dashboard');
    } catch (err) {
      setError(err.message || 'Registration failed. Please check your information.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-container">
      <div className="auth-card" style={{ maxWidth: '640px' }}>
        <div className="auth-header">
          <div className="auth-brand-logos">
            <img src={sangamLogo} alt="Kammavari Sangham" className="auth-emblem" />
            <img src={leftLogo} alt="KSIT Crest" className="auth-emblem" />
          </div>
          <h2 className="auth-title">Faculty Registration</h2>
          <p className="auth-subtitle">K. S. Institute of Technology • Create Faculty Account</p>
        </div>

        {error && (
          <div className="alert alert-error" style={{ marginBottom: '1.25rem' }}>
            <AlertCircle size={18} />
            <span>{error}</span>
          </div>
        )}

        {pendingApprovalMessage ? (
          <div className="alert alert-success" style={{ flexDirection: 'column', alignItems: 'flex-start', gap: '0.75rem', marginBottom: '1rem' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontWeight: 700 }}>
              <CheckCircle2 size={18} />
              <span>Awaiting Administrator Approval</span>
            </div>
            <p style={{ margin: 0, fontSize: '0.9rem', lineHeight: 1.5 }}>{pendingApprovalMessage}</p>
            <Link to="/login" className="btn btn-primary btn-sm">
              Back to Sign In
            </Link>
          </div>
        ) : (
          <>

            {/* Continue with Google */}
            <button
              type="button"
              className="btn btn-secondary btn-block"
              onClick={handleGoogleSignIn}
              disabled={googleLoading || loading}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: '0.75rem',
                marginBottom: '1.25rem',
                width: '100%',
                fontWeight: 600
              }}
            >
              <svg width="18" height="18" viewBox="0 0 24 24">
                <path fill="#4285F4" d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" />
                <path fill="#34A853" d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" />
                <path fill="#FBBC05" d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z" />
                <path fill="#EA4335" d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z" />
              </svg>
              <span>{googleLoading ? 'Connecting to Google...' : 'Continue with Google'}</span>
            </button>

            <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem', marginBottom: '1.25rem', color: 'var(--color-text-muted)', fontSize: '0.85rem' }}>
              <div style={{ flex: 1, height: '1px', background: 'var(--color-border)' }}></div>
              <span>or register with email</span>
              <div style={{ flex: 1, height: '1px', background: 'var(--color-border)' }}></div>
            </div>

            <form ref={formRef} onKeyDown={handleKeyDown} onSubmit={handleSubmit} className="auth-form">
              <div className="form-grid-2 form-grid-2-compact">
                <div className="form-group" style={{ gridColumn: 'span 2' }}>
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
                  label="College Email Address"
                  placeholder="abc@gmail.com"
                  otpInputId="reg-verification-code"
                  invalidEmailMessage="Please enter a valid college email address first."
                  lockedHint="Verify your college email with the 6-digit OTP to unlock Department, Designation, and Password fields."
                  onClearParentError={() => setError('')}
                  onUnlockedFocus={() => departmentSelectRef.current?.focus()}
                  wrapperStyle={{ gridColumn: 'span 2' }}
                />

                {emailVerified && (
                  <>
                    {/* Department with Add New Modal */}
                    <div className="form-group">
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                        <label className="form-label" style={{ marginBottom: 0 }}>Department *</label>
                        <button
                          type="button"
                          onClick={() => setShowDeptModal(true)}
                          style={{ background: 'none', border: 'none', color: 'var(--color-primary)', fontSize: '0.75rem', fontWeight: 600, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.2rem' }}
                        >
                          <Plus size={12} />
                          <span>Add New</span>
                        </button>
                      </div>
                      <select
                        ref={departmentSelectRef}
                        className="form-control"
                        value={department}
                        onChange={(e) => setDepartment(e.target.value)}
                        required
                      >
                        <option value="">Select Department...</option>
                        {departments.map(d => (
                          <option key={d.id} value={d.name}>
                            {d.name} {d.code ? `(${d.code})` : ''}
                          </option>
                        ))}
                      </select>
                    </div>

                    {/* Designation with Dynamic Add New Modal */}
                    <div className="form-group">
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.35rem' }}>
                        <label className="form-label" style={{ marginBottom: 0 }}>Designation *</label>
                        <button
                          type="button"
                          onClick={() => setShowDesigModal(true)}
                          style={{ background: 'none', border: 'none', color: 'var(--color-primary)', fontSize: '0.75rem', fontWeight: 600, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: '0.2rem' }}
                        >
                          <Plus size={12} />
                          <span>Add New</span>
                        </button>
                      </div>
                      <select
                        className="form-control"
                        value={designation}
                        onChange={(e) => setDesignation(e.target.value)}
                        required
                      >
                        <option value="">Select Designation...</option>
                        {designations.map(d => (
                          <option key={d.id} value={d.title}>
                            {d.title}
                          </option>
                        ))}
                      </select>
                    </div>

                    {/* Staff / Faculty ID (Optional) */}
                    <div className="form-group">
                      <FormFieldLabel optional>Staff / Faculty ID</FormFieldLabel>
                      <div className="input-with-icon">
                        <IdCard size={16} className="input-icon" />
                        <input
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

                    {/* Show / Hide Password Fields */}
                    <div className="form-group">
                      <div className="password-label-row">
                        <label className="form-label">Password *</label>
                        <PasswordInfoButton />
                      </div>
                      <PasswordField
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        placeholder="Enter your password"
                        autoComplete="new-password"
                        required
                      />
                      <PasswordRequirementsChecklist password={password} />
                    </div>

                    <div className="form-group">
                      <label className="form-label">Confirm Password *</label>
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
                  </>
                )}
              </div>

              {emailVerified && (
                <button
                  type="submit"
                  className="btn btn-primary btn-block"
                  disabled={
                    loading ||
                    googleLoading ||
                    !emailVerified ||
                    phone.replace(/\D/g, '').length < 10 ||
                    !evaluatePasswordPolicy(password).isValid ||
                    password !== confirmPassword
                  }
                  style={{ marginTop: '1.25rem', width: '100%' }}
                >
                  <span>
                    {loading ? 'Creating Faculty Account...' : 'Create Faculty Account'}
                  </span>
                  <ArrowRight size={16} />
                </button>
              )}
            </form>
          </>
        )}

        <div className="auth-footer">
          <p>
            Already have an account?{' '}
            <Link to="/login" className="auth-link">
              Sign In
            </Link>
          </p>
        </div>
      </div>

      <InlineDepartmentModal
        isOpen={showDeptModal}
        onClose={() => setShowDeptModal(false)}
        onCreated={handleDepartmentCreated}
      />

      <InlineDesignationModal
        isOpen={showDesigModal}
        onClose={() => setShowDesigModal(false)}
        onCreated={handleDesignationCreated}
      />
    </div>
  );
}
