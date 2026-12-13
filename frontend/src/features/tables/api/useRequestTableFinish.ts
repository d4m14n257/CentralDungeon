import { useMutation, useQueryClient } from '@tanstack/react-query'

import { queryKeys } from '@/api/queryKeys'

import { gameTablesApi } from './gameTablesApi'
import type { ChangeTableStatusRequest } from '../types'

/**
 * The Primary **asking** for closing a table that ran its course.
 *
 * **Asking is not doing**: the table moves to `FinishRequested` and a `TableFinish` request lands in
 * the admin tray, while the table keeps its dates until an admin answers.
 *
 * **It invalidates the shared tray too**: the request it just created is work waiting on an admin.
 *
 * @param tableId the table the request is about
 * @returns the mutation, taking the justification
 */
export function useRequestTableFinish(tableId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: ChangeTableStatusRequest) => gameTablesApi.requestFinish(tableId, request),
    // The dialog is still open over the button, so a refusal belongs there and not in a toast.
    meta: { showsItsOwnError: true },
    onSuccess: (table) => {
      queryClient.setQueryData(queryKeys.tables.managedDetail(tableId), table)
      void queryClient.invalidateQueries({ queryKey: queryKeys.tables.statusHistory(tableId) })
      void queryClient.invalidateQueries({ queryKey: queryKeys.tables.lists() })
      void queryClient.invalidateQueries({ queryKey: queryKeys.tables.adminAll() })
      void queryClient.invalidateQueries({ queryKey: queryKeys.queue.all() })
      void queryClient.invalidateQueries({ queryKey: queryKeys.requests.adminAll() })
      void queryClient.invalidateQueries({ queryKey: queryKeys.requests.mineAll() })
    },
  })
}
