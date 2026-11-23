/**
 * Shrink a camera photo before it goes to the API.
 *
 * Phone originals run 5–15 MB. Tomcat drops anything over 10 MB with an empty
 * 400 before our controller runs, and the vision step refuses more than 8 MB,
 * so an unshrunk photo often never reaches Gemini. A 1280px JPEG is plenty for
 * food recognition and uploads in a fraction of the time.
 */
// 900 KB also keeps invite photos under that endpoint's 1 MB cap.
export const PHOTO_MAX_SIDE = 1280
export const PHOTO_MAX_BYTES = 900_000

/** JPEG copy no larger than `maxBytes`; throws when even the lowest quality will not fit. */
export async function compressPhoto(file: Blob, maxSide = PHOTO_MAX_SIDE, maxBytes = PHOTO_MAX_BYTES): Promise<File> {
  // createImageBitmap applies the EXIF rotation, so the copy is upright.
  const bitmap = await createImageBitmap(file)
  try {
    const scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(bitmap.width * scale)
    canvas.height = Math.round(bitmap.height * scale)
    canvas.getContext('2d')?.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    for (const quality of [0.8, 0.6, 0.4]) {
      const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', quality))
      if (blob && blob.size <= maxBytes) return new File([blob], 'photo.jpg', { type: 'image/jpeg' })
    }
  } finally {
    bitmap.close()
  }
  throw new Error('That photo is too large. Try another one.')
}
