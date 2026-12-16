'use client'

import {useTranslation} from '@/locales'
import {useEffect, useMemo, useRef, useState} from 'react'
import type {AssistantArtifact} from '@/types/assistant-api'
import {createPrevizWorkspaceApi, type PrevizBuildArtifact} from '@/utils/previz/remote-workspace'
import {assistantErrorMessage} from '@/utils/assistant/assistant-request-coordinator'
import {PrevizBuildFiles} from './previz-build-files'
import {previzBuildArtifactBytes} from '@/utils/previz/build-artifact-bytes'
import {downloadPreviz} from '@/utils/previz/export'

export function PrevizBuildResult({projectId, artifact}: {projectId: string; artifact: AssistantArtifact}) {
    const translate = useTranslation()
    const api = useMemo(createPrevizWorkspaceApi, [projectId])
    const [manifest, setManifest] = useState<Omit<PrevizBuildArtifact, 'contentBase64' | 'mimeType'> | null>(null)
    const [error, setError] = useState('')
    const [retry, setRetry] = useState(0)
    const [downloading, setDownloading] = useState(false),
        [downloadError, setDownloadError] = useState('')
    const downloadingRef = useRef(false),
        identity = useRef(''),
        downloadGeneration = useRef(0)
    const stepId = artifact.producerStepId
    const currentIdentity = projectId + ':' + stepId
    identity.current = currentIdentity
    useEffect(() => {
        identity.current = currentIdentity
        ++downloadGeneration.current
        downloadingRef.current = false
        setDownloading(false)
        setDownloadError('')
        return () => {
            identity.current = ''
            ++downloadGeneration.current
        }
    }, [currentIdentity])
    const steps = useMemo(() => (stepId ? [stepId] : []), [stepId])
    useEffect(() => {
        let active = true
        setManifest(null)
        setError('')
        if (!stepId) {
            setError(translate('components.previz.previz.build.result.d64df4b2'))
            return
        }
        void api
            .buildManifest(projectId, stepId)
            .then((value) => {
                if (value.runtimeStepId !== stepId || value.projectId !== projectId)
                    throw new Error(translate('components.previz.previz.build.result.b02abe56'))
                if (active) {
                    setManifest(value)
                    setError('')
                }
            })
            .catch((failure) => {
                if (active) setError(assistantErrorMessage(failure))
            })
        return () => {
            active = false
        }
    }, [api, projectId, stepId, retry])
    const download = async () => {
        if (downloadingRef.current || !stepId || !manifest || manifest.runtimeStepId !== stepId) return
        const expected = currentIdentity,
            generation = downloadGeneration.current
        downloadingRef.current = true
        setDownloading(true)
        setDownloadError('')
        try {
            const value = await api.artifact(projectId, stepId)
            if (
                value.projectId !== projectId ||
                value.runtimeStepId !== stepId ||
                value.sourceVersionId !== manifest.sourceVersionId ||
                value.artifact.sha256 !== manifest.artifact.sha256
            )
                throw new Error(translate('components.previz.previz.build.result.b2940dd6'))
            const bytes = await previzBuildArtifactBytes(value)
            if (identity.current === expected && generation === downloadGeneration.current)
                downloadPreviz(new Blob([bytes], {type: 'model/gltf-binary'}), `scene-${stepId}.glb`)
        } catch (failure) {
            if (identity.current === expected && generation === downloadGeneration.current)
                setDownloadError(assistantErrorMessage(failure))
        } finally {
            if (identity.current === expected && generation === downloadGeneration.current) {
                downloadingRef.current = false
                setDownloading(false)
            }
        }
    }
    return (
        <article
            className="assistant-inline-artifact"
            aria-label={translate('components.previz.previz.build.result.076ea612')}
        >
            <header>{translate('components.previz.previz.build.result.076ea612')}</header>
            {manifest ? (
                <>
                    <p>
                        {translate('components.previz.previz.build.result.849e04ec', {
                            p0: manifest.engine === 'blender' ? 'Blender' : 'Three.js'
                        })}
                    </p>
                    <p>{translate('components.previz.previz.build.result.97ff9843')}</p>
                    <div className="pv-reference-images">
                        <button type="button" disabled={downloading} onClick={() => void download()}>
                            {downloading
                                ? translate('components.previz.previz.build.result.f5de6f8a')
                                : translate('components.previz.previz.build.result.7b4669f2')}
                        </button>
                    </div>
                    {downloadError ? <p role="alert">{downloadError}</p> : null}
                    {manifest.warnings.length ? (
                        <details>
                            <summary>
                                {translate('components.previz.previz.build.result.283d7535', {
                                    p0: manifest.warnings.length ?? ''
                                })}
                            </summary>
                            <ul>
                                {manifest.warnings.map((warning, index) => (
                                    <li key={index}>
                                        {warning.code === 'LIGHT_NOT_EXPORTED'
                                            ? translate('components.previz.previz.build.result.f8357627', {
                                                  p0:
                                                      (warning.type === 'AREA'
                                                          ? translate('components.previz.previz.build.result.41fb899f')
                                                          : warning.type === 'HemisphereLight'
                                                            ? translate(
                                                                  'components.previz.previz.build.result.e4d335e8'
                                                              )
                                                            : warning.type) ?? '',
                                                  p1:
                                                      (manifest.nativeArtifacts?.length
                                                          ? translate('components.previz.previz.build.result.14a2f60d')
                                                          : '') ?? ''
                                              })
                                            : translate('components.previz.previz.build.result.3de65f01', {
                                                  p0: warning.code ?? ''
                                              })}
                                    </li>
                                ))}
                            </ul>
                        </details>
                    ) : null}
                    <PrevizBuildFiles projectId={projectId} stepIds={steps} />
                </>
            ) : !error ? (
                <p role="status">{translate('components.previz.previz.build.result.857616a0')}</p>
            ) : null}
            {error ? (
                <p role="alert">
                    {error}
                    <button type="button" onClick={() => setRetry((value) => value + 1)}>
                        {translate('components.previz.previz.build.result.6da6187b')}
                    </button>
                </p>
            ) : null}
        </article>
    )
}
