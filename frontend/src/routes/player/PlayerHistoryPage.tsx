import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

import { AttendanceSummaryView } from '@/components/AttendanceSummaryView'
import { EmptyState } from '@/components/EmptyState'
import { ErrorState } from '@/components/ErrorState'
import { LoadMore } from '@/components/LoadMore'
import { Skeleton } from '@/components/ui/skeleton'
import { PageHeader } from '@/components/PageHeader'
import { tableDetailPath } from '@/config/paths'
import { useTimeZone } from '@/hooks/useTimeZone'
import { formatDate } from '@/lib/date'
import { TableStatusBadge, useTableHistory } from '@/features/tables'

/**
 * `/player/history` - every table this reader played at whose run is over, `Finished` or
 * `Canceled`, with how it ended for them.
 *
 * It exists because `/player/my-tables` stopped answering for these the moment it was scoped to
 * live tables only: a table does not vanish from someone's record the day it closes, it moves here.
 *
 * **An empty list reads as news, not as a problem** (an empty state is not an error): nobody who has never finished a table did anything wrong, so the empty state
 * says exactly that and nothing that could be mistaken for an error.
 */
export function PlayerHistoryPage() {
  const { t, i18n } = useTranslation('tables')
  const timeZone = useTimeZone()
  // isLoadingError, not isError: a background refetch that fails must not hide a list that already
  // loaded.
  const { data, isPending, isLoadingError, refetch, fetchNextPage, hasNextPage, isFetchingNextPage } = useTableHistory()

  const entries = data?.pages.flatMap((page) => page.content) ?? []
  const total = data?.pages[0]?.totalElements ?? 0

  return (
    <div className="space-y-4">
      {/* A table no longer in the "my tables" list looks lost until somebody explains it moved on its own:
         that is what the help of this screen says. */}
      <PageHeader title={t('history.title')} help="players.history" />
      {isPending && (
        <div className="space-y-2">
          {Array.from({ length: 3 }, (_, index) => (
            <Skeleton key={index} className="h-20 rounded-lg" />
          ))}
        </div>
      )}
      {isLoadingError && <ErrorState onRetry={() => void refetch()} />}
      {data && entries.length === 0 && <EmptyState title={t('history.emptyTitle')} description={t('history.emptyDescription')} />}
      {entries.length > 0 && (
        <>
          <ul className="list-divided">
            {entries.map((entry) => (
              <li key={entry.id} className="flex flex-wrap items-start justify-between gap-4 px-4 py-3">
                <div className="min-w-0 space-y-1">
                  <p className="truncate font-medium">
                    <Link to={tableDetailPath(entry.id)} className="hover:underline">
                      {entry.name}
                    </Link>
                  </p>
                  {/* A row that predates the migration recording when it closed has no date to show. */}
                  {entry.closedAt && (
                    <p className="text-fg-subtle text-xs">
                      {/* The date goes through lib/date.ts: locale and zone are parameters, never
                          constants. */}
                      {t('history.closedOn', { date: formatDate(entry.closedAt, i18n.language, timeZone) })}
                    </p>
                  )}
                </div>
                <div className="flex flex-col items-end gap-2">
                  <TableStatusBadge status={entry.status} />
                  <AttendanceSummaryView summary={entry.attendance} />
                </div>
              </li>
            ))}
          </ul>
          <LoadMore
            hasMore={hasNextPage}
            isLoading={isFetchingNextPage}
            onLoadMore={() => void fetchNextPage()}
            shown={entries.length}
            total={total}
          />
        </>
      )}
    </div>
  )
}

export { PlayerHistoryPage as Component }
