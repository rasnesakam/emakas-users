import {useState, type FormEvent} from "react";
import {Button} from "@components/shadcn/ui/button";
import {Input} from "@components/shadcn/ui/input";
import {Label} from "@components/shadcn/ui/label";
import {useAuthContext} from "@contexts/AuthContext";
import {changePassword} from "@services/users";

export function AccountPage() {
    const {auth} = useAuthContext();
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState("");
    const [saved, setSaved] = useState(false);

    async function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        const form = event.currentTarget;
        const values = new FormData(form);
        const currentPassword = String(values.get("currentPassword"));
        const newPassword = String(values.get("newPassword"));
        setError("");
        setSaved(false);

        if (newPassword !== values.get("confirmation")) {
            setError("The new passwords do not match.");
            return;
        }
        if (newPassword.trim() === "" || new TextEncoder().encode(newPassword).length > 72) {
            setError("Enter a non-blank password of at most 72 UTF-8 bytes.");
            return;
        }
        if (newPassword === currentPassword) {
            setError("Choose a password different from your current password.");
            return;
        }
        if (!auth) {
            setError("Sign in again to change your password.");
            return;
        }

        setSaving(true);
        try {
            await changePassword(auth.access_token, currentPassword, newPassword);
            form.reset();
            setSaved(true);
        } catch (failure) {
            setError(failure instanceof Error ? failure.message : "Could not change your password.");
        } finally {
            setSaving(false);
        }
    }

    return (
        <section className="mx-auto w-full max-w-lg px-6 py-8">
            <h1 className="text-2xl font-semibold">Change password</h1>
            <form className="mt-6 space-y-5" onSubmit={submit}>
                <fieldset className="space-y-4" disabled={saving}>
                    <div className="space-y-2">
                        <Label htmlFor="current-password">Current password</Label>
                        <Input id="current-password" name="currentPassword" type="password"
                               autoComplete="current-password" required/>
                    </div>
                    <div className="space-y-2">
                        <Label htmlFor="new-password">New password</Label>
                        <Input id="new-password" name="newPassword" type="password"
                               autoComplete="new-password" minLength={8} required
                               aria-describedby="password-requirements"/>
                        <p id="password-requirements" className="text-sm text-muted-foreground">
                            Use at least 8 characters and at most 72 UTF-8 bytes.
                        </p>
                    </div>
                    <div className="space-y-2">
                        <Label htmlFor="confirm-password">Confirm new password</Label>
                        <Input id="confirm-password" name="confirmation" type="password"
                               autoComplete="new-password" required/>
                    </div>
                </fieldset>
                <Button type="submit" disabled={saving}>{saving ? "Saving…" : "Change password"}</Button>
                {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
                {saved && <p role="status" className="text-sm">Your password has been changed.</p>}
            </form>
        </section>
    );
}
