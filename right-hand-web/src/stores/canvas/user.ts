import {translate as translateGlobal} from '@/locales'
import {create} from 'zustand'
import type {User} from '@/types/creation'
import type {UserBalanceFromApi} from '@/types/business-api'
import {userBalance, userProfile} from '@/utils/business-api'
import {mapUserInfoFromApiToUser} from '@/utils/user-profile'
import {AUTH_TOKEN_STORAGE_KEY, AUTH_USER_STORAGE_KEY, CANVAS_GATEWAY_AUTH_STORAGE_KEY} from './storage-keys'

const isClient = () => typeof window !== 'undefined'

const LOCAL_USER: User = {
    id: 'local',
    username: '',
    email: '',
    role: 'user',
    balance: 120
}

interface UserStoreState {
    user: User | null
    token: string
    profileLoading: boolean
    hydrateFromStorage: () => void
    setUser: (user: User) => void
    setToken: (token: string) => void
    login: (user: User, token: string) => void
    logout: () => void
    fetchProfile: () => Promise<User | null>
    fetchBalance: () => Promise<UserBalanceFromApi | null>
}

export const useUserStore = create<UserStoreState>((set, get) => ({
    user: LOCAL_USER,
    token: '',
    profileLoading: false,

    hydrateFromStorage() {
        if (!isClient()) return
        const token = localStorage.getItem(AUTH_TOKEN_STORAGE_KEY) || ''
        const rawUser = localStorage.getItem(AUTH_USER_STORAGE_KEY)
        let user: User | null = null
        if (rawUser) {
            try {
                user = JSON.parse(rawUser) as User
            } catch {
                user = LOCAL_USER
            }
        }
        set({token, user: user ?? LOCAL_USER})
    },

    setUser(user) {
        set({user})
        if (isClient()) {
            localStorage.setItem(AUTH_USER_STORAGE_KEY, JSON.stringify(user))
        }
    },

    setToken(token) {
        set({token})
        if (isClient()) {
            localStorage.setItem(AUTH_TOKEN_STORAGE_KEY, token)
        }
    },

    login(user, token) {
        get().setUser(user)
        get().setToken(token)
    },

    logout() {
        set({user: LOCAL_USER, token: '', profileLoading: false})
        if (isClient()) {
            localStorage.removeItem(AUTH_TOKEN_STORAGE_KEY)
            localStorage.removeItem(AUTH_USER_STORAGE_KEY)
            localStorage.removeItem(CANVAS_GATEWAY_AUTH_STORAGE_KEY)
        }
    },

    async fetchProfile() {
        if (!get().token) return null
        set({profileLoading: true})
        try {
            const info = await userProfile()
            const mapped = mapUserInfoFromApiToUser(info, {
                fallbackEmail: get().user?.email,
                role: get().user?.role
            })
            get().setUser(mapped)
            return mapped
        } catch {
            return null
        } finally {
            set({profileLoading: false})
        }
    },

    async fetchBalance() {
        if (!get().token) return null
        try {
            const data = await userBalance()
            const user = get().user
            if (user) {
                get().setUser({
                    ...user,
                    balance: data.balance,
                    frozenBalance: data.frozenBalance,
                    totalRecharge: data.totalRecharge,
                    totalConsumption: data.totalConsumption
                })
            }
            return data
        } catch {
            return null
        }
    }
}))

export const selectIsLoggedIn = (s: UserStoreState) => !!s.token
export const selectUserName = (s: UserStoreState) =>
    s.user?.username?.trim() ||
    translateGlobal(
        s.user?.id === 'local'
            ? 'components.supporting.stores.canvas.user.a78101fd'
            : 'components.supporting.stores.canvas.user.b1883627'
    )
export const selectUserRole = (s: UserStoreState) => s.user?.role || 'user'
