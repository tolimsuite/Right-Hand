import {translate as translateGlobal} from '@/locales'

export class AnimationSamples {
    readonly times: number[] = [];
    readonly values: number[] = [];
    private previousTime = 0;
    private previous: number[] | undefined;

    finish() {
        if (this.previous && this.times[this.times.length - 1] !== this.previousTime) {
            this.times.push(this.previousTime);
            this.values.push(...this.previous);
        }
    }

    append(time: number, value: readonly number[]) {
        if (this.previous && this.previous.length !== value.length)
            throw new Error(translateGlobal('components.supporting.utils.previz.animation.samples.dba99eed'));
        const changed = !this.previous || value.some((v, i) => v !== this.previous![i]);
        if (changed) {
            if (this.previous && this.times[this.times.length - 1] !== this.previousTime) {
                this.times.push(this.previousTime);
                this.values.push(...this.previous);
            }
            this.times.push(time);
            this.values.push(...value);
            this.previous = Array.from(value);
        }
        this.previousTime = time;
    }
}
