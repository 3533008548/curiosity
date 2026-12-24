/** Fixed cases only. No input from the offline content bundle is executed. */
function restore(saved: number | null): number {
    return saved ?? 50
}

const numbers = (a: number, b: number) => a - b
const ids = (): number[] => [2, 10, 3]
console.log(JSON.stringify([restore(0), restore(null), ids().sort(undefined), ids().sort(numbers)]))
