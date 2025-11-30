/*
 * KissFFT - A simple FFT library
 * Copyright (c) 2003-2010 Mark Borgerding
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *     * Redistributions of source code must retain the above copyright
 *       notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above copyright
 *       notice, this list of conditions and the following disclaimer in the
 *       documentation and/or other materials provided with the distribution.
 *     * Neither the author nor the names of any contributors may be used to
 *       endorse or promote products derived from this software without
 *       specific prior written permission.
 */

#ifndef KISS_FFT_H
#define KISS_FFT_H

#include <stdlib.h>
#include <stdio.h>
#include <math.h>
#include <string.h>

#ifdef __cplusplus
extern "C" {
#endif

#ifndef kiss_fft_scalar
#define kiss_fft_scalar float
#endif

typedef struct {
    kiss_fft_scalar r;
    kiss_fft_scalar i;
} kiss_fft_cpx;

struct kiss_fft_state {
    int nfft;
    int inverse;
    int factors[64];
    kiss_fft_cpx twiddles[1];
};

typedef struct kiss_fft_state* kiss_fft_cfg;

/*
 * kiss_fft_alloc
 *
 * Initialize a FFT (or IFFT) algorithm's cfg/state buffer.
 *
 * nfft: the number of samples in the FFT
 * inverse_fft: 0 = forward FFT, non-zero = inverse FFT
 * mem: NULL to allocate memory, or a pointer to a preallocated buffer
 * lenmem: pointer to the size of mem (if mem != NULL)
 *
 * Returns: a pointer to the FFT config/state buffer
 */
kiss_fft_cfg kiss_fft_alloc(int nfft, int inverse_fft, void* mem, size_t* lenmem);

/*
 * kiss_fft
 *
 * Perform an FFT on the input buffer and store the result in the output buffer.
 *
 * cfg: FFT config returned by kiss_fft_alloc
 * fin: input buffer (nfft complex samples)
 * fout: output buffer (nfft complex samples)
 */
void kiss_fft(kiss_fft_cfg cfg, const kiss_fft_cpx* fin, kiss_fft_cpx* fout);

/*
 * kiss_fft_stride
 *
 * Same as kiss_fft but with stride between samples.
 */
void kiss_fft_stride(kiss_fft_cfg cfg, const kiss_fft_cpx* fin, kiss_fft_cpx* fout, int fin_stride);

/*
 * kiss_fft_free
 *
 * Free memory allocated by kiss_fft_alloc.
 */
void kiss_fft_free(void* mem);

/*
 * kiss_fft_cleanup
 *
 * Clean up any cached data.
 */
void kiss_fft_cleanup(void);

/*
 * Returns the smallest integer k such that n <= (k * p1 * p2 * ...)
 * where p1, p2, ... are all of the FFT's supported prime factors.
 */
int kiss_fft_next_fast_size(int n);

#define kiss_fftr_next_fast_size_real(n) (kiss_fft_next_fast_size((n+1)>>1)<<1)

#ifdef __cplusplus
}
#endif

#endif /* KISS_FFT_H */
