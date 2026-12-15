export function assistantArtifactIsDeliverable(artifact: { presentationRole?: string }): boolean {
    return artifact.presentationRole !== 'INTERNAL_STATE'
}
