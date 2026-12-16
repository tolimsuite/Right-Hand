'use client'

import {useTranslation} from '@/locales'
import './publication-feedback-styles'

export function PublicationFormFeedback({error, pending}: {error: string; pending: boolean}) {
    const translate = useTranslation()
    return (
        <div className="publication-form-feedback">
            {error ? (
                <p role="alert">{error}</p>
            ) : pending ? (
                <p role="status">{translate('components.share.publication.publication.form.feedback.5928edf1')}</p>
            ) : null}
        </div>
    )
}
