import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { toast } from 'sonner'

import { StatusNotice } from '@/components/StatusNotice'
import { Button } from '@/components/ui/button'
import { masterTablesPath } from '@/config/paths'
import { HelpLink } from '@/features/help'
import {
  JustifiedTableActionDialog,
  pauseRequestErrorKey,
  useCancelTable,
  useDeleteTable,
  useRequestTableCancel,
  useRequestTableFinish,
  useRequestTablePause,
  useResubmitTable,
  useSetSeekingPlayers,
  useStartTable,
  useSubmitTableForReview,
  type GameTableStatus,
} from '@/features/tables'
import { useConfirm } from '@/hooks/useConfirm'
import { useDisclosure } from '@/hooks/useDisclosure'

/**
 * The statuses the Primary cancels outright: the table has not been public, so nobody else is
 * affected. Mirror of the backend's direct-cancel rule.
 */
const DIRECT_CANCEL_STATUSES: GameTableStatus[] = ['Preparation', 'ChangesRequested']
/**
 * The statuses in which cancelling is **asked** and an admin decides: people have already seen or
 * joined the table. `PauseRequested` is absent on purpose, a pause is already waiting on an answer
 * and the table may not be cancelled until it is given.
 */
const REQUEST_CANCEL_STATUSES: GameTableStatus[] = ['Opened', 'InProgress', 'Pause']
/** Only what was never public is deleted; everything else is cancelled and stays in the history. */
const DELETABLE_STATUSES: GameTableStatus[] = ['Draft', 'Preparation', 'ChangesRequested']

/** What {@link MasterTableStatusNotice} takes. */
export interface MasterTableStatusNoticeProps {
  /** The table. */
  tableId: string
  /** Where it stands. */
  status: GameTableStatus
  /** Whether the reader is its Primary: every transition but asking for a pause is theirs alone. */
  isPrimary: boolean
  /** Whether the table is looking for players. */
  seekingPlayers: boolean
  /** The seats, or null when there is no limit. */
  maxPlayers: number | null
  /** The players seated now. */
  playerCount: number
}

/**
 * Where the table stands, said above its tabs, with every decision its masters can take about it right
 * there: send it to review, resend it, start it, ask to finish it or to pause it, cancel it (asking
 * when it is already public) or delete it. The master's twin of `AdminTableStatusNotice`.
 *
 * **It replaced the "Status" tab**, which mixed deciding with reading and put the decisions at the end of
 * the last tab. The history stayed behind as a tab of its own (`MasterTableHistoryTab`).
 *
 * **Finishing and cancelling a public table are asked, never done**: the Primary asks with a reason and
 * an admin decides, so the table sits in `FinishRequested` or `CancelRequested` meanwhile and the
 * notice offers nothing but the wait. Only a table that is still private is cancelled outright.
 *
 * **Asking for a pause is any master's; the rest is the Primary's.** The backend takes a pause request
 * from a co-master, because the one running the sessions is exactly who knows the table has to stop —
 * and **asking is not pausing**: while the request waits the table still promises its dates, which is
 * what the `PauseRequested` sentence says.
 *
 * Every status has its sentence, including the ones with nothing to decide, so the notice never
 * disappears and the reader learns where to look.
 *
 * @param props.tableId   the table
 * @param props.status    where it stands
 * @param props.isPrimary whether the reader is its Primary
 * @param props.seekingPlayers whether the table is looking for players
 * @param props.maxPlayers the seats, or null when unlimited
 * @param props.playerCount the players seated now
 */
export function MasterTableStatusNotice({
  tableId,
  status,
  isPrimary,
  seekingPlayers,
  maxPlayers,
  playerCount,
}: MasterTableStatusNoticeProps) {
  const { t } = useTranslation('master')
  const confirm = useConfirm()
  const navigate = useNavigate()
  const submitForReview = useSubmitTableForReview(tableId)
  const resubmit = useResubmitTable(tableId)
  const start = useStartTable(tableId)
  const requestFinish = useRequestTableFinish(tableId)
  const requestCancel = useRequestTableCancel(tableId)
  const cancel = useCancelTable(tableId)
  const remove = useDeleteTable(tableId)
  const requestPause = useRequestTablePause(tableId)
  const setSeeking = useSetSeekingPlayers(tableId)
  const cancelDialog = useDisclosure()
  const pauseDialog = useDisclosure()
  const finishDialog = useDisclosure()
  const cancelRequestDialog = useDisclosure()

  /** Every one-way step is confirmed first, saying what follows. */
  async function confirmThen(key: 'submit' | 'resubmit' | 'start', mutate: (onSuccess: () => void) => void) {
    const confirmed = await confirm({ title: t(`status.${key}ConfirmTitle`), description: t(`status.${key}ConfirmDescription`) })
    if (!confirmed) return
    mutate(() => toast.success(t(`status.${key}Success`)))
  }

  async function handleDelete() {
    const confirmed = await confirm({ title: t('status.deleteConfirmTitle'), description: t('status.deleteConfirmDescription') })
    if (!confirmed) return
    remove.mutate(undefined, {
      onSuccess: () => {
        toast.success(t('status.deleteSuccess'))
        void navigate(masterTablesPath())
      },
    })
  }

  /** Turning the call for players on or off changes what the whole community sees, so it is confirmed like the other acts. */
  async function handleSeeking(turnOn: boolean) {
    const key = turnOn ? 'seekingOn' : 'seekingOff'
    const confirmed = await confirm({ title: t(`status.${key}ConfirmTitle`), description: t(`status.${key}ConfirmDescription`) })
    if (!confirmed) return
    setSeeking.mutate(turnOn, { onSuccess: () => toast.success(t(`status.${key}Success`)) })
  }

  const safe: ReactNode[] = []
  if (isPrimary && status === 'Draft') {
    safe.push(
      <Button
        key="submit"
        size="sm"
        disabled={submitForReview.isPending}
        onClick={() => void confirmThen('submit', (onSuccess) => submitForReview.mutate(undefined, { onSuccess }))}
      >
        {t('status.submit')}
      </Button>,
    )
  }
  if (isPrimary && status === 'ChangesRequested') {
    safe.push(
      <Button
        key="resubmit"
        size="sm"
        disabled={resubmit.isPending}
        onClick={() => void confirmThen('resubmit', (onSuccess) => resubmit.mutate(undefined, { onSuccess }))}
      >
        {t('status.resubmit')}
      </Button>,
    )
  }
  if (isPrimary && status === 'Opened') {
    safe.push(
      <Button
        key="start"
        size="sm"
        disabled={start.isPending}
        onClick={() => void confirmThen('start', (onSuccess) => start.mutate(undefined, { onSuccess }))}
      >
        {t('status.start')}
      </Button>,
    )
  }
  if (isPrimary && status === 'InProgress') {
    safe.push(
      <Button key="finish" size="sm" disabled={requestFinish.isPending} onClick={() => finishDialog.open()}>
        {t('status.requestFinish')}
      </Button>,
    )
  }
  // Only from a table that is actually running: there is nothing to pause before it started, and
  // `PauseRequested` is already on the other side of this act.
  if (status === 'InProgress') {
    safe.push(
      <Button key="pause" size="sm" variant="outline" disabled={requestPause.isPending} onClick={() => pauseDialog.open()}>
        {t('status.requestPause')}
      </Button>,
    )
  }

  // Any master may widen or close the call for players on a running table. Turning it on with every
  // seat taken is refused by the backend, so the button says why it is off instead of failing.
  const isFull = maxPlayers != null && playerCount >= maxPlayers
  if (status === 'InProgress') {
    const turnOn = !seekingPlayers
    safe.push(
      <Button
        key="seeking"
        size="sm"
        variant="outline"
        disabled={setSeeking.isPending || (turnOn && isFull)}
        onClick={() => void handleSeeking(turnOn)}
      >
        {t(turnOn ? 'status.seekingOn' : 'status.seekingOff')}
      </Button>,
    )
  }

  // What the call for players is doing, or why it cannot be turned on: said in the notice, where a
  // disabled button's reason stays readable.
  const seekingHint =
    status !== 'InProgress' ? undefined : (
      <>
        {seekingPlayers ? t('status.seekingActive') : isFull ? t('status.seekingFull') : t('status.seekingIdle')}{' '}
        <HelpLink section="masters.seeking">{t('status.seekingHelpLink')}</HelpLink>
      </>
    )

  const destructive: ReactNode[] = []
  if (isPrimary && DIRECT_CANCEL_STATUSES.includes(status)) {
    destructive.push(
      <Button key="cancel" size="sm" variant="destructive" onClick={() => cancelDialog.open()}>
        {t('status.cancel')}
      </Button>,
    )
  }
  if (isPrimary && REQUEST_CANCEL_STATUSES.includes(status)) {
    destructive.push(
      <Button
        key="requestCancel"
        size="sm"
        variant="destructive"
        disabled={requestCancel.isPending}
        onClick={() => cancelRequestDialog.open()}
      >
        {t('status.requestCancel')}
      </Button>,
    )
  }
  if (isPrimary && DELETABLE_STATUSES.includes(status)) {
    destructive.push(
      <Button key="delete" size="sm" variant="outline" disabled={remove.isPending} onClick={() => void handleDelete()}>
        {t('status.delete')}
      </Button>,
    )
  }

  const hasSafe = safe.length > 0
  const hasDestructive = destructive.length > 0

  // Cancelling and deleting go apart at the right when there are other buttons to keep them away from;
  // alone, they stay where a button is read first.
  return (
    <>
      <StatusNotice
        title={t(`notice.${status}.title`)}
        description={t(`notice.${status}.description`)}
        hint={seekingHint}
        actions={hasSafe ? safe : hasDestructive ? destructive : undefined}
        destructiveActions={hasSafe && hasDestructive ? destructive : undefined}
      />
      <JustifiedTableActionDialog
        open={cancelDialog.isOpen}
        onOpenChange={cancelDialog.close}
        title={t('status.cancelDialogTitle')}
        description={t('status.cancelDialogDescription')}
        submitLabel={t('status.cancel')}
        review={{ title: t('status.cancelConfirmTitle'), description: t('status.cancelConfirmDescription') }}
        destructive
        isPending={cancel.isPending}
        onConfirm={(justification) => {
          cancel.mutate(
            { justification },
            {
              onSuccess: () => {
                toast.success(t('status.cancelSuccess'))
                cancelDialog.close()
              },
            },
          )
        }}
      />
      <RequestDialog
        kind="Pause"
        request={requestPause}
        open={pauseDialog.isOpen}
        onClose={pauseDialog.close}
        helpLink={<HelpLink section="masters.pause">{t('status.requestPauseHelpLink')}</HelpLink>}
      />
      <RequestDialog kind="Finish" request={requestFinish} open={finishDialog.isOpen} onClose={finishDialog.close} />
      <RequestDialog
        kind="Cancel"
        request={requestCancel}
        open={cancelRequestDialog.isOpen}
        onClose={cancelRequestDialog.close}
        destructive
      />
    </>
  )
}

/** What {@link RequestDialog} takes. */
interface RequestDialogProps {
  /** Which request this is: its texts are `status.request<kind>…`. */
  kind: 'Pause' | 'Finish' | 'Cancel'
  /** The mutation that sends it. */
  request: Pick<ReturnType<typeof useRequestTablePause>, 'mutate' | 'isPending' | 'error'>
  open: boolean
  onClose: () => void
  /** A link to the explanation of how the request works, when there is one. */
  helpLink?: ReactNode
  /** Whether the request ends the table, which colors the button. */
  destructive?: boolean
}

/**
 * The master asking for an admin's decision on their table, with the reason that decision is made
 * on. One dialog for the three requests because they differ only in their texts and their mutation.
 *
 * **Asking is not doing**: the review step says the table carries on as it is until an admin answers.
 *
 * @param props.kind the request
 * @param props.request the mutation that sends it
 * @param props.open whether the dialog is showing
 * @param props.onClose called to dismiss it, and after a success
 * @param props.helpLink a link to the explanation, when there is one
 * @param props.destructive whether the request ends the table
 */
function RequestDialog({ kind, request, open, onClose, helpLink, destructive }: RequestDialogProps) {
  const { t } = useTranslation('master')
  const errorKey = pauseRequestErrorKey(request.error)
  return (
    <JustifiedTableActionDialog
      open={open}
      onOpenChange={onClose}
      title={t(`status.request${kind}DialogTitle`)}
      description={t(`status.request${kind}DialogDescription`)}
      submitLabel={t(`status.request${kind}`)}
      review={{ title: t(`status.request${kind}ConfirmTitle`), description: t(`status.request${kind}ConfirmDescription`) }}
      destructive={destructive === true}
      isPending={request.isPending}
      errorMessage={errorKey === null ? null : t(errorKey)}
      help={
        <p className="text-fg-subtle text-xs">
          {t(`status.request${kind}Hint`)} {helpLink}
        </p>
      }
      onConfirm={(justification) => {
        request.mutate(
          { justification },
          {
            onSuccess: () => {
              toast.success(t(`status.request${kind}Success`))
              onClose()
            },
          },
        )
      }}
    />
  )
}
