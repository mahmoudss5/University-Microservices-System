import { useState } from "react";
import { Key, Lock, ShieldCheck } from "lucide-react";
import { toast } from "sonner";
import SettingsInput from "./SettingsInput";
import type { ActiveSession } from "../../../Interfaces/settings";
import { getUserId } from "../../../Services/authService";
import { changePassword } from "../../../Services/userService";

/** Matches the server-side rule on UpdateUserRequest.password. */
const MIN_PASSWORD_LENGTH = 6;

interface SecurityTabProps {
    passwordStatus: string;
    sessions: ActiveSession[];
}

function ActiveSessionItem({ session }: { session: ActiveSession }) {
    return (
        <div className="flex items-center justify-between py-2 border-b border-gray-100 last:border-0">
            <div>
                <p className="text-sm text-gray-700">{session.device}</p>
                <p className="text-xs text-gray-400">{session.time}</p>
            </div>
            {session.isCurrent ? (
                <span className="text-xs text-green-600 bg-green-50 px-3 py-1 rounded-full font-semibold">
                    Current
                </span>
            ) : (
                <button className="text-xs text-red-500 border border-red-400 px-3 py-1 rounded-full font-semibold hover:bg-red-50 transition">
                    Revoke
                </button>
            )}
        </div>
    );
}

function validatePasswordChange(current: string, next: string, confirm: string): string | null {
    if (!current) return "Enter your current password";
    if (next.length < MIN_PASSWORD_LENGTH) return `New password must be at least ${MIN_PASSWORD_LENGTH} characters`;
    if (next !== confirm) return "New passwords do not match";
    if (next === current) return "New password must be different from the current one";
    return null;
}

export default function SecurityTab({ passwordStatus, sessions }: SecurityTabProps) {
    const [currentPassword, setCurrentPassword] = useState("");
    const [newPassword, setNewPassword] = useState("");
    const [confirmPassword, setConfirmPassword] = useState("");
    const [isSaving, setIsSaving] = useState(false);

    const handleChangePassword = async () => {
        const error = validatePasswordChange(currentPassword, newPassword, confirmPassword);
        if (error) {
            toast.error(error);
            return;
        }
        setIsSaving(true);
        try {
            await changePassword(getUserId(), currentPassword, newPassword);
            setCurrentPassword("");
            setNewPassword("");
            setConfirmPassword("");
            toast.success("Password updated successfully");
        } catch (err) {
            toast.error(err instanceof Error ? err.message : "Failed to change password");
        } finally {
            setIsSaving(false);
        }
    };

    return (
        <div className="flex flex-col gap-5 max-w-md">
            <div className="p-4 bg-green-50 rounded-xl border-l-4 border-green-500">
                <p className="text-sm font-semibold text-green-700">✅ {passwordStatus}</p>
            </div>

            <SettingsInput
                label="Current Password"
                icon={<Key size={14} />}
                type="password"
                value={currentPassword}
                onChange={setCurrentPassword}
                placeholder="Enter current password"
                disabled={isSaving}
            />
            <SettingsInput
                label="New Password"
                icon={<Lock size={14} />}
                type="password"
                value={newPassword}
                onChange={setNewPassword}
                placeholder={`Min. ${MIN_PASSWORD_LENGTH} characters`}
                disabled={isSaving}
            />
            <SettingsInput
                label="Confirm New Password"
                icon={<Lock size={14} />}
                type="password"
                value={confirmPassword}
                onChange={setConfirmPassword}
                placeholder="Repeat new password"
                disabled={isSaving}
            />
            <button
                type="button"
                onClick={handleChangePassword}
                disabled={isSaving}
                className="self-start px-4 py-2 bg-gradient-to-r from-blue-600 to-purple-600 text-white text-sm font-semibold rounded-lg hover:opacity-90 transition disabled:opacity-50 disabled:cursor-not-allowed"
            >
                {isSaving ? "Updating..." : "Update Password"}
            </button>

            <div className="flex items-center justify-between p-4 bg-gray-50 rounded-xl border border-gray-200">
                <div>
                    <p className="text-sm font-semibold text-gray-800">Two-Factor Authentication</p>
                    <p className="text-xs text-gray-400 mt-0.5">Extra layer of security for your account</p>
                </div>
                <button className="px-4 py-1.5 bg-gradient-to-r from-blue-600 to-purple-600 text-white text-xs font-semibold rounded-lg hover:opacity-90 transition">
                    Enable
                </button>
            </div>

            <div className="p-4 bg-gray-50 rounded-xl border border-gray-200">
                <p className="text-sm font-semibold text-gray-800 mb-3 flex items-center gap-2">
                    <ShieldCheck size={15} /> Active Sessions
                </p>
                {sessions.map(s => (
                    <ActiveSessionItem key={s.device} session={s} />
                ))}
            </div>
        </div>
    );
}
