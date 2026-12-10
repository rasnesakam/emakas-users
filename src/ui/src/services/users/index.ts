import {User} from "@models/User.ts";

// Deprecated
export async function getUserInvitationLink(user: User): Promise<string> {
    return Promise.resolve(user).then(() => "Here is the link");
}

export async function inviteUser(user: User): Promise<User> {
    return Promise.resolve(user);
}

export async function changePassword(token: string, currentPassword: string, newPassword: string): Promise<void> {
    const response = await fetch("/api/user/password", {
        method: "PUT",
        credentials: "omit",
        headers: {
            "Authorization": `Bearer ${token}`,
            "Content-Type": "application/json",
        },
        body: JSON.stringify({currentPassword, newPassword}),
    });

    switch (response.status) {
        case 204:
            return;
        case 400:
            throw new Error("Enter a valid new password that differs from your current password.");
        case 401:
        case 403:
            throw new Error("Sign in again to change your password.");
        case 409:
            throw new Error("Your password changed during this request. Try again with your current password.");
        case 422:
            throw new Error("Your current password is incorrect.");
        default:
            throw new Error("Could not change your password. Please try again.");
    }
}
