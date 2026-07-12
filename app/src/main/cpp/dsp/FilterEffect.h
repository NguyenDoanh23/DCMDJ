#pragma once
#include <cmath>

namespace dcmdj {

/**
 * Biquad filter — supports LP, HP, BP modes.
 * Coefficients updated via setCutoff().
 */
class BiquadFilter {
public:
    enum class Type { LowPass, HighPass, BandPass };

    BiquadFilter() = default;

    void setup(Type type, float cutoffHz, float sampleRate, float Q = 0.707f) {
        const float w0  = 2.f * M_PI * cutoffHz / sampleRate;
        const float cosW = std::cos(w0);
        const float sinW = std::sin(w0);
        const float alpha = sinW / (2.f * Q);

        float b0, b1, b2, a0, a1, a2;
        switch (type) {
            case Type::LowPass:
                b0 = (1.f - cosW) / 2.f;
                b1 =  1.f - cosW;
                b2 = (1.f - cosW) / 2.f;
                break;
            case Type::HighPass:
                b0 =  (1.f + cosW) / 2.f;
                b1 = -(1.f + cosW);
                b2 =  (1.f + cosW) / 2.f;
                break;
            case Type::BandPass:
                b0 =  sinW / 2.f;
                b1 =  0.f;
                b2 = -sinW / 2.f;
                break;
        }
        a0 =  1.f + alpha;
        a1 = -2.f * cosW;
        a2 =  1.f - alpha;

        mB0 = b0 / a0; mB1 = b1 / a0; mB2 = b2 / a0;
        mA1 = a1 / a0; mA2 = a2 / a0;
    }

    float process(float x) {
        float y = mB0 * x + mB1 * mX1 + mB2 * mX2
                           - mA1 * mY1 - mA2 * mY2;
        mX2 = mX1; mX1 = x;
        mY2 = mY1; mY1 = y;
        return y;
    }

private:
    float mB0{1}, mB1{0}, mB2{0};
    float mA1{0}, mA2{0};
    float mX1{0}, mX2{0};
    float mY1{0}, mY2{0};
};

} // namespace dcmdj
