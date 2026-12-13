import { IdCard } from 'lucide-react'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'

import { EmptyState } from '@/components/EmptyState'
import { ErrorState } from '@/components/ErrorState'
import { IconAction } from '@/components/IconAction'
import { RichTextView } from '@/components/RichTextView'
import { Skeleton } from '@/components/ui/skeleton'
import { useTimeZone } from '@/hooks/useTimeZone'
import { formatDateTime } from '@/lib/date'

import { useTaskSubmissions } from '../api/useTaskSubmissions'
import type { SubmittedFile } from '../types'

export interface TaskSubmissionsPanelProps {
  /** The task whose answers to show. */
  taskId: string
  /**
   * How to render the files of one answer.
   *
   * A render prop because the file list belongs to `features/files` and a feature never imports from
   * another: the screen composing the two is where they meet.
   */
  renderFiles: (files: SubmittedFile[]) => ReactNode
  /** Opens a person's card, for whoever answered and whoever has not. Absent, no action. */
  onOpenPerson?: ((userId: string) => void) | undefined
}

/**
 * What came in for one task, and who has not answered.
 *
 * **Answers accumulate and none replaces another**, so this is a history read forwards rather
 * than "the latest version": somebody who sent three drafts appears three times, in order, and the
 * master decides which one they meant. There is no accept and no reject, because judging an answer
 * takes a criterion the software does not have.
 *
 * **The missing list is a list of people to talk to**. It offers no action, and that is
 * deliberate: not answering blocks nothing and removes nobody, so an "expulsar" button here would be
 * the interface promising something the rules refuse.
 *
 * Its query runs on mount, which is when the row was expanded: `CollapsibleSection` does not render
 * its children while closed, so a board of fifteen tasks costs one request and not fifteen.
 *
 * @param props.taskId      the task
 * @param props.renderFiles how to render the files of an answer
 * @param props.onOpenPerson opens a person's card
 */
export function TaskSubmissionsPanel({ taskId, renderFiles, onOpenPerson }: TaskSubmissionsPanelProps) {
  const { t, i18n } = useTranslation('tasks')
  // isLoadingError, not isError: a failed background refetch must not replace data already on screen with an error.
  const { data, isPending, isLoadingError, refetch } = useTaskSubmissions(taskId)
  const timeZone = useTimeZone()

  if (isPending) {
    return <Skeleton className="h-24 w-full" />
  }

  if (isLoadingError || !data) {
    return <ErrorState onRetry={() => void refetch()} />
  }

  return (
    <div className="space-y-6">
      <section className="space-y-2">
        <h4 className="section-label">{t('submissions.title')}</h4>
        {data.submissions.length === 0 ? (
          <EmptyState title={t('submissions.emptyTitle')} description={t('submissions.emptyDescription')} />
        ) : (
          <ul className="list-divided-bare">
            {data.submissions.map((submission) => (
              <li key={submission.submissionId} className="space-y-2 py-3">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <span className="flex items-center gap-1">
                    <span className="text-sm font-medium">{submission.userName}</span>
                    {onOpenPerson && (
                      <IconAction
                        label={t('submissions.viewRecord', { name: submission.userName })}
                        icon={<IdCard className="size-4" />}
                        onClick={() => onOpenPerson(submission.userId)}
                      />
                    )}
                  </span>
                  {submission.submittedAt && (
                    <span className="text-fg-muted text-xs">{formatDateTime(submission.submittedAt, i18n.language, timeZone)}</span>
                  )}
                </div>
                {submission.content && <RichTextView html={submission.content} />}
                {submission.files.length > 0 && renderFiles(submission.files)}
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="space-y-2">
        <h4 className="section-label">{t('submissions.missingTitle', { missing: data.missing.length, total: data.recipientCount })}</h4>
        {data.missing.length === 0 ? (
          <p className="text-fg-muted text-sm">{t('submissions.nobodyMissing')}</p>
        ) : (
          <>
            <ul className="flex flex-wrap gap-2">
              {data.missing.map((recipient) => (
                <li key={recipient.userId} className="border-border bg-raised flex items-center gap-1 rounded-md border px-2 py-1 text-xs">
                  {recipient.userName}
                  {onOpenPerson && (
                    <IconAction
                      label={t('submissions.viewRecord', { name: recipient.userName })}
                      icon={<IdCard className="size-4" />}
                      onClick={() => onOpenPerson(recipient.userId)}
                    />
                  )}
                </li>
              ))}
            </ul>
            {/* Stated where it is easiest to forget: this list is information, not a sanction. */}
            <p className="text-fg-muted text-xs">{t('submissions.missingHint')}</p>
          </>
        )}
      </section>
    </div>
  )
}
