import { useCallback, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { deleteAiKey, getAiKey, getAiProviders, saveAiKey, testAiKey } from '@/api/endpoints/ai';
import { queryKeys } from '@/api/queryKeys';
import type { AiKeyView, SaveAiKeyRequest } from '@/api/types';
import { useSession } from './sessionContext';

/** What the key endpoints answer once a key is removed. */
export const NO_KEY: AiKeyView = {
  configured: false,
  provider: null,
  displayName: null,
  last4: null,
  model: null,
  status: null,
  lastCheckedAt: null,
  lastUsedAt: null,
};

/** The providers a user may bring a key for, from the server (names, key links, default models): none are in the code. */
export function useAiProviders() {
  const { status } = useSession();
  return useQuery({
    queryKey: queryKeys.aiProviders,
    queryFn: ({ signal }) => getAiProviders(signal),
    enabled: status === 'authenticated',
    staleTime: 10 * 60_000,
  });
}

/** The caller's key, without the key: provider, last four characters, model, status and times. */
export function useAiKey() {
  const { status } = useSession();
  return useQuery({ queryKey: queryKeys.aiKey, queryFn: ({ signal }) => getAiKey(signal), enabled: status === 'authenticated' });
}

export type SaveOutcome = { view: AiKeyView } | { error: unknown };

/**
 * Saves a key: the server checks it with its provider first and stores nothing unless the provider accepts it. Deliberately not a
 * `useMutation`: TanStack keeps a mutation's variables in its cache, and the pasted key must live nowhere but the call itself.
 * The outcome is returned to the caller; only `pending` is kept here.
 */
export function useSaveAiKey() {
  const queryClient = useQueryClient();
  const [pending, setPending] = useState(false);

  const save = useCallback(
    async (request: SaveAiKeyRequest): Promise<SaveOutcome> => {
      setPending(true);
      try {
        const view = await saveAiKey(request);
        queryClient.setQueryData(queryKeys.aiKey, view);
        return { view };
      } catch (error) {
        return { error };
      } finally {
        setPending(false);
      }
    },
    [queryClient],
  );
  return { save, pending };
}

/** Checks the stored key with its provider again; the answer is the new status. */
export function useTestAiKey() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => testAiKey(),
    onSuccess: (view) => queryClient.setQueryData(queryKeys.aiKey, view),
    onError: () => queryClient.invalidateQueries({ queryKey: queryKeys.aiKey }),
  });
}

/** Removes the key: Ask AI is locked again until a new one is saved. */
export function useDeleteAiKey() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => deleteAiKey(),
    onSuccess: () => queryClient.setQueryData(queryKeys.aiKey, NO_KEY),
    onSettled: () => queryClient.invalidateQueries({ queryKey: queryKeys.aiKey }),
  });
}

/** Re-reads the key after the chat said it is missing or was rejected, so the page shows the right state. */
export function useRefreshAiKey() {
  const queryClient = useQueryClient();
  return useCallback(() => queryClient.invalidateQueries({ queryKey: queryKeys.aiKey }), [queryClient]);
}
