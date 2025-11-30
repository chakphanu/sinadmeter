/*
 * KissFFT Real FFT
 * Copyright (c) 2003-2010 Mark Borgerding
 * BSD License - see kiss_fft.h
 */

#ifndef KISS_FFTR_H
#define KISS_FFTR_H

#include "kiss_fft.h"

#ifdef __cplusplus
extern "C" {
#endif

typedef struct kiss_fftr_state* kiss_fftr_cfg;

/*
 * kiss_fftr_alloc
 *
 * Allocate a kiss_fftr_cfg for real-valued FFT.
 * nfft must be even.
 *
 * nfft: the number of real samples in the FFT
 * inverse_fft: 0 = forward FFT, non-zero = inverse FFT
 * mem: NULL to allocate memory, or a pointer to a preallocated buffer
 * lenmem: pointer to the size of mem (if mem != NULL)
 *
 * Returns: a pointer to the FFT config/state buffer
 */
kiss_fftr_cfg kiss_fftr_alloc(int nfft, int inverse_fft, void* mem, size_t* lenmem);

/*
 * kiss_fftr
 *
 * Perform a forward FFT on real-valued input.
 *
 * cfg: config returned by kiss_fftr_alloc
 * timedata: input buffer (nfft real samples)
 * freqdata: output buffer (nfft/2+1 complex samples)
 *
 * Note: The output has nfft/2+1 complex values due to conjugate symmetry.
 */
void kiss_fftr(kiss_fftr_cfg cfg, const kiss_fft_scalar* timedata, kiss_fft_cpx* freqdata);

/*
 * kiss_fftri
 *
 * Perform an inverse FFT to recover real-valued output.
 *
 * cfg: config returned by kiss_fftr_alloc (with inverse_fft=1)
 * freqdata: input buffer (nfft/2+1 complex samples)
 * timedata: output buffer (nfft real samples)
 */
void kiss_fftri(kiss_fftr_cfg cfg, const kiss_fft_cpx* freqdata, kiss_fft_scalar* timedata);

/*
 * kiss_fftr_free
 *
 * Free memory allocated by kiss_fftr_alloc.
 */
void kiss_fftr_free(void* mem);

#ifdef __cplusplus
}
#endif

#endif /* KISS_FFTR_H */
