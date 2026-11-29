import { create } from "zustand";
export type Answer = string | string[] | number | null;
export interface Attempt {
  id: string;
  title: string;
  status: string;
  serverTime: string;
  deadlineAt: string;
  revision: number;
  currentPosition: number;
  questions: {
    id: string;
    position: number;
    prompt: string;
    imageUrl: string | null;
    kind: string;
    marks: number;
    options: { option_key: string; text: string }[];
  }[];
  answers: Record<string, Answer>;
  flagged: string[];
}
interface State {
  attemptId: string | null;
  answers: Record<string, Answer>;
  flagged: string[];
  currentPosition: number;
  hydrate: (attempt: Attempt) => void;
  answer: (id: string, value: Answer) => void;
  flag: (id: string) => void;
  go: (position: number) => void;
}
export const useAttemptStore = create<State>((set) => ({
  attemptId: null,
  answers: {},
  flagged: [],
  currentPosition: 1,
  hydrate: (attempt) =>
    set({
      attemptId: attempt.id,
      answers: attempt.answers,
      flagged: attempt.flagged,
      currentPosition: attempt.currentPosition,
    }),
  answer: (id, value) =>
    set((state) => ({ answers: { ...state.answers, [id]: value } })),
  flag: (id) =>
    set((state) => ({
      flagged: state.flagged.includes(id)
        ? state.flagged.filter((q) => q !== id)
        : [...state.flagged, id],
    })),
  go: (currentPosition) => set({ currentPosition }),
}));
