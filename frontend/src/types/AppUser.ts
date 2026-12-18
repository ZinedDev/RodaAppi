export type AppUserType = undefined | null | {
    id: string | undefined | null;
    // the public name the person chose; null until they picked one (then the app asks for it)
    username: string | undefined | null;
    // from when the name may be changed again ("2027-01-10T12:00:00"); null = now
    usernameChangeAllowedFrom?: string | null;
}

export type UserProps = {
    appUser:AppUserType | undefined | null;
    setAppUser: (user:AppUserType | undefined | null) => void;
}
