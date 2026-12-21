package com.campus.booking.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AdminTransferRequest {

    @NotBlank(message = "Target administrator email address is required")
    @Email(message = "Please enter a valid target email address")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String targetEmail;

    @Size(max = 150, message = "Full name must not exceed 150 characters")
    private String targetFullName;

    @Size(max = 20, message = "Phone number must not exceed 20 characters")
    private String targetPhone;

    private String newAdminPassword;

    @NotBlank(message = "Your current administrator password is required")
    private String currentPassword;

    private String verificationCode;

    public String getTargetEmail() {
        return targetEmail;
    }

    public void setTargetEmail(String targetEmail) {
        this.targetEmail = targetEmail;
    }

    public String getTargetFullName() {
        return targetFullName;
    }

    public void setTargetFullName(String targetFullName) {
        this.targetFullName = targetFullName;
    }

    public String getTargetPhone() {
        return targetPhone;
    }

    public void setTargetPhone(String targetPhone) {
        this.targetPhone = targetPhone;
    }

    public String getNewAdminPassword() {
        return newAdminPassword;
    }

    public void setNewAdminPassword(String newAdminPassword) {
        this.newAdminPassword = newAdminPassword;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public void setCurrentPassword(String currentPassword) {
        this.currentPassword = currentPassword;
    }

    public String getVerificationCode() {
        return verificationCode;
    }

    public void setVerificationCode(String verificationCode) {
        this.verificationCode = verificationCode;
    }
}
