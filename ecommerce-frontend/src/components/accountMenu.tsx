import { Link } from "react-router-dom";
import { PiMapPin, PiPackage, PiQuestion, PiShieldCheck, PiSignOut, PiSquaresFour } from "react-icons/pi";
import { useDispatch } from "react-redux";
import toast from "react-hot-toast";
import { User } from "../types/types";
import { userNotExist } from "../redux/reducer/userReducer";

/** Signed-in user's menu body; shared by the header dropdown and the mobile bottom sheet. */
const AccountMenu = ({ user, onClose }: { user: User; onClose: () => void }) => {
  const dispatch = useDispatch();

  const logoutHandler = () => {
    dispatch(userNotExist());
    toast.success("Signed Out Successfully");
    onClose();
  };

  return (
    <div className="account-menu">
      <div className="account-menu__who">
        <strong>{user.name}</strong>
        <small>{user.email}</small>
      </div>
      <div>
        {user.role === "admin" && (
          <Link onClick={onClose} to={"/admin/analytics"}>
            <PiSquaresFour />
            Admin dashboard
          </Link>
        )}

        <Link onClick={onClose} to={"/orders"}>
          <PiPackage />
          My orders
        </Link>

        <Link onClick={onClose} to={"/account/addresses"}>
          <PiMapPin />
          Saved addresses
        </Link>
        <Link onClick={onClose} to={"/account/privacy"}>
          <PiShieldCheck />
          Privacy &amp; data
        </Link>

        <Link onClick={onClose} to={"/help"}>
          <PiQuestion />
          Help Centre
        </Link>

        <button onClick={logoutHandler}>
          <PiSignOut />
          Sign out
        </button>
      </div>
    </div>
  );
};

export default AccountMenu;
