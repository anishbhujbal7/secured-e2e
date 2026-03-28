import { create } from 'zustand';

export type DashboardView = 'chats' | 'groups' | 'invoice';

interface UIStore {
    activeView: DashboardView;
    setActiveView: (view: DashboardView) => void;
    isSidebarOpen: boolean;
    setSidebarOpen: (open: boolean) => void;
}

export const useUIStore = create<UIStore>((set) => ({
    activeView: 'chats',
    setActiveView: (view) => set({ activeView: view }),
    isSidebarOpen: true,
    setSidebarOpen: (open) => set({ isSidebarOpen: open }),
}));
