import React, { useEffect, useRef, useState } from 'react';
import { api } from '../services/api';
import FormFieldLabel from './FormFieldLabel';
import {
  Mail,
  AlertCircle,
  ShieldCheck,
  RefreshCw,
  CheckCircle2,
  Lock
} from 'lucide-react';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function EmailOtpVerificationSection({
  email,
  onEmailChange,
  fullName,
  emailVerified,
  onVerifiedChange,
  verificationCode,
  onVerificationCodeChange,
  label = 'Email Address',
  placeholder = 'abc@gmail.com',
  otpInputId = 'registration-verification-code',
  invalidEmailMessage = 'Please enter a valid email address first.',
  expiryHint = 'Validate the 6-digit code below to continue.',
  lockedHint = 'Verify your email with a 6-digit OTP to unlock the remaining registration fields.',
  onClearParentError,
  onUnlockedFocus,
  wrapperStyle
}) {
  const [codeSent, setCodeSent] = useState(false);
  const [sendingCode, setSendingCode] = useState(false);
  const [verifyingCode, setVerifyingCode] = useState(false);
  const [otpError, setOtpError] = useState('');
  const [otpNotice, setOtpNotice] = useState('');
  const [resendCooldown, setResendCooldown] = useState(0);
  const [mailDelivered, setMailDelivered] = useState(true);
  const [smtpConfigured, setSmtpConfigured] = useState(true);

  const emailInputRef = useRef(null);
  const sendBtnRef = useRef(null);
  const otpInputRef = useRef(null);

  useEffect(() => {
    if (resendCooldown <= 0) return;
    const id = setTimeout(() => setResendCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearTimeout(id);
  }, [resendCooldown]);

  const notifyValidationRequired = ({ focusTarget = false } = {}) => {
    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail || !EMAIL_REGEX.test(cleanEmail)) {
      setOtpNotice('');
      setOtpError(invalidEmailMessage);
      if (focusTarget) {
        emailInputRef.current?.focus();
      }
      return;
    }

    setOtpError('');
    if (codeSent) {
      setOtpNotice('Please enter the 6-digit OTP sent to your email and click "Verify OTP" to unlock the next fields.');
      if (focusTarget) {
        otpInputRef.current?.focus();
      }
    } else {
      setOtpNotice('Email verification required — click "Send Verification Code" and validate your 6-digit OTP before filling the next fields.');
      if (focusTarget) {
        sendBtnRef.current?.focus();
      }
    }
  };

  const handleSendCode = async () => {
    const cleanEmail = email.trim().toLowerCase();
    if (!cleanEmail || !EMAIL_REGEX.test(cleanEmail)) {
      setOtpNotice('');
      setOtpError(invalidEmailMessage);
      emailInputRef.current?.focus();
      return;
    }
    if (resendCooldown > 0 || sendingCode) return;

    if (onClearParentError) onClearParentError();
    setOtpError('');
    setOtpNotice('');
    setSendingCode(true);
    try {
      const res = await api.sendRegistrationCode({
        email: cleanEmail,
        fullName: (fullName || '').trim()
      });
      setMailDelivered(Boolean(res.data?.mailDelivered));
      setSmtpConfigured(Boolean(res.data?.smtpConfigured ?? res.data?.mailDelivered));
      setResendCooldown(res.data?.resendCooldownSeconds || 60);
      onVerificationCodeChange('');
      onVerifiedChange(false);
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

  const handleVerifyCode = async () => {
    const cleanEmail = email.trim().toLowerCase();
    const cleanCode = verificationCode.trim();
    if (!/^\d{6}$/.test(cleanCode)) {
      setOtpNotice('');
      setOtpError('Please enter the 6-digit verification code.');
      otpInputRef.current?.focus();
      return;
    }

    if (onClearParentError) onClearParentError();
    setOtpError('');
    setOtpNotice('');
    setVerifyingCode(true);
    try {
      await api.verifyRegistrationCode({ email: cleanEmail, code: cleanCode });
      onVerifiedChange(true);
      if (onUnlockedFocus) {
        setTimeout(() => {
          onUnlockedFocus();
        }, 0);
      }
    } catch (err) {
      setOtpError(err.message || 'Invalid verification code.');
    } finally {
      setVerifyingCode(false);
    }
  };

  const handleEmailKeyDown = (e) => {
    if (e.key !== 'Enter') return;
    if (emailVerified) return; // Let useFormEnterNavigation advance to next field once verified

    e.preventDefault();
    e.stopPropagation();
    notifyValidationRequired({ focusTarget: true });
  };

  const handleEmailBlur = (e) => {
    if (emailVerified || !email.trim()) return;
    const nextTarget = e.relatedTarget;
    if (nextTarget && (sendBtnRef.current?.contains(nextTarget) || otpInputRef.current?.contains(nextTarget))) {
      return;
    }
    notifyValidationRequired({ focusTarget: false });
  };

  const handleOtpKeyDown = (e) => {
    if (e.key !== 'Enter') return;
    e.preventDefault();
    e.stopPropagation();
    if (/^\d{6}$/.test(verificationCode.trim())) {
      handleVerifyCode();
    } else {
      setOtpNotice('');
      setOtpError('Please enter the 6-digit verification code.');
    }
  };

  const handleLockedAreaKeyDown = (e) => {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      e.stopPropagation();
      notifyValidationRequired({ focusTarget: true });
    }
  };

  return (
    <div className="form-group" style={wrapperStyle}>
      <FormFieldLabel required>{label}</FormFieldLabel>
      <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'stretch' }}>
        <div className="input-with-icon" style={{ flex: '1 1 240px' }}>
          <Mail size={16} className="input-icon" />
          <input
            ref={emailInputRef}
            type="email"
            className="form-control"
            placeholder={placeholder}
            value={email}
            onChange={(e) => {
              onEmailChange(e.target.value);
              if (codeSent || emailVerified || otpError || otpNotice) {
                setCodeSent(false);
                onVerifiedChange(false);
                onVerificationCodeChange('');
                setOtpError('');
                setOtpNotice('');
              }
            }}
            onKeyDown={handleEmailKeyDown}
            onBlur={handleEmailBlur}
            required
          />
        </div>
        {!emailVerified && (
          <button
            ref={sendBtnRef}
            type="button"
            className="btn btn-secondary"
            onClick={handleSendCode}
            disabled={sendingCode || resendCooldown > 0 || !email.trim()}
            style={{ whiteSpace: 'nowrap', fontWeight: 600 }}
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
        <div
          className="alert alert-error"
          role="alert"
          style={{ marginTop: '0.6rem', marginBottom: 0, padding: '0.55rem 0.75rem', fontSize: '0.84rem' }}
        >
          <AlertCircle size={15} />
          <span>{otpError}</span>
        </div>
      )}

      {!otpError && otpNotice && !emailVerified && (
        <div
          role="alert"
          style={{
            marginTop: '0.6rem',
            padding: '0.55rem 0.8rem',
            borderRadius: '8px',
            backgroundColor: '#fffbeb',
            border: '1px solid #fde68a',
            color: '#92400e',
            display: 'flex',
            alignItems: 'center',
            gap: '0.45rem',
            fontSize: '0.83rem',
            fontWeight: 600
          }}
        >
          <AlertCircle size={15} style={{ flexShrink: 0 }} />
          <span>{otpNotice}</span>
        </div>
      )}

      {codeSent && !emailVerified && (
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
              ? <>We sent a 6-digit code to <strong>{email.trim().toLowerCase()}</strong>. {expiryHint}</>
              : smtpConfigured
                ? <>SMTP is configured, but could not reach the mail server. Check your network connection or the Spring Boot backend console for the 6-digit code generated for <strong>{email.trim().toLowerCase()}</strong>.</>
                : <>SMTP is not configured locally. Check the Spring Boot backend console for the 6-digit code generated for <strong>{email.trim().toLowerCase()}</strong>.</>}
          </p>
          <div style={{ display: 'flex', gap: '0.5rem', flexWrap: 'wrap', alignItems: 'center' }}>
            <input
              ref={otpInputRef}
              id={otpInputId}
              type="text"
              inputMode="numeric"
              maxLength={6}
              className="form-control"
              placeholder="6-digit OTP"
              value={verificationCode}
              onChange={(e) => {
                onVerificationCodeChange(e.target.value.replace(/\D/g, '').slice(0, 6));
                if (otpError) setOtpError('');
                if (otpNotice) setOtpNotice('');
              }}
              onKeyDown={handleOtpKeyDown}
              style={{ flex: '1 1 150px', maxWidth: '200px' }}
            />
            <button
              type="button"
              className="btn btn-primary btn-sm"
              onClick={handleVerifyCode}
              disabled={verifyingCode || !/^\d{6}$/.test(verificationCode.trim())}
            >
              {verifyingCode ? 'Verifying...' : 'Verify OTP'}
            </button>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={resendCooldown > 0 || sendingCode}
              onClick={handleSendCode}
            >
              <RefreshCw size={13} />
              <span>{resendCooldown > 0 ? `${resendCooldown}s` : 'Resend'}</span>
            </button>
          </div>
        </div>
      )}

      {emailVerified ? (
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
          <span>Email verified ({email.trim().toLowerCase()})</span>
        </div>
      ) : (
        <div
          role="button"
          tabIndex={0}
          onClick={() => notifyValidationRequired({ focusTarget: true })}
          onKeyDown={handleLockedAreaKeyDown}
          style={{
            marginTop: '0.7rem',
            padding: '0.65rem 0.85rem',
            borderRadius: '8px',
            backgroundColor: '#f8fafc',
            border: '1px dashed #cbd5e1',
            color: 'var(--color-text-secondary)',
            display: 'flex',
            alignItems: 'center',
            gap: '0.5rem',
            fontSize: '0.82rem',
            cursor: 'pointer'
          }}
        >
          <Lock size={14} style={{ color: 'var(--color-ksit-navy)', flexShrink: 0 }} />
          <span>{lockedHint}</span>
        </div>
      )}
    </div>
  );
}
