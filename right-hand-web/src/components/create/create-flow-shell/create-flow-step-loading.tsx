import {useTranslation} from '@/locales'
import {AppLoadingIndicator} from '@/components/share/feedback/app-loading-indicator'

interface CreateFlowStepLoadingProps {
    label?: string
}

export function CreateFlowStepLoading({
                                          label
                                      }: CreateFlowStepLoadingProps) {
    const translate = useTranslation()
    const resolvedLabel =
        label ?? translate('components.create.create.flow.shell.create.flow.step.loading.be7cef40')
    return (
        <div
            className="create-step-swap-placeholder"
            role="status"
            aria-live="polite"
            aria-label={resolvedLabel}
        >
            <AppLoadingIndicator label={resolvedLabel} inline/>
        </div>
    )
}
