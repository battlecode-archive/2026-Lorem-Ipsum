import math
import mpmath as mp

def integral_value(prec=50):
    """
    Computes ∫_2^{10^1000+1} 1/(n ln n) dn
    using arbitrary precision arithmetic.
    
    prec = number of decimal digits of precision
    """
    mp.mp.dps = prec
    
    upper = mp.power(10, 1000)
    return mp.log(mp.log(upper)) - mp.log(mp.log(2))

print("Min: ")
print(integral_value(100))
print("Max")
print(1 / (2 * math.log(2)) +integral_value(80))
